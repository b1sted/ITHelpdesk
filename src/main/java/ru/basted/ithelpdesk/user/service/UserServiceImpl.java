package ru.basted.ithelpdesk.user.service;

import java.util.List;
import java.util.Locale;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import ru.basted.ithelpdesk.core.dto.PageResponse;
import ru.basted.ithelpdesk.core.exception.BadRequestException;
import ru.basted.ithelpdesk.core.exception.ConflictException;
import ru.basted.ithelpdesk.core.exception.NotFoundException;
import ru.basted.ithelpdesk.core.security.CurrentUser;
import ru.basted.ithelpdesk.department.entity.Department;
import ru.basted.ithelpdesk.department.repository.DepartmentRepository;
import ru.basted.ithelpdesk.ticket.repository.TicketRepository;
import ru.basted.ithelpdesk.ticket.service.AgentCapacityPolicy;
import ru.basted.ithelpdesk.user.dto.UserCreateRequest;
import ru.basted.ithelpdesk.user.dto.UserLimitsRequest;
import ru.basted.ithelpdesk.user.dto.UserPasswordChangeRequest;
import ru.basted.ithelpdesk.user.dto.UserResponse;
import ru.basted.ithelpdesk.user.dto.UserUpdateRequest;
import ru.basted.ithelpdesk.user.entity.User;
import ru.basted.ithelpdesk.user.entity.UserRole;
import ru.basted.ithelpdesk.user.mapper.UserMapper;
import ru.basted.ithelpdesk.user.repository.UserRepository;

@Service
public class UserServiceImpl implements UserService {
    private static final String LAST_ADMIN_MESSAGE =
            "Нельзя заблокировать или лишить роли последнего администратора";

    private final UserRepository repository;
    private final UserMapper mapper;
    private final DepartmentRepository departmentRepository;
    private final TicketRepository ticketRepository;
    private final PasswordEncoder passwordEncoder;
    private final CurrentUser currentUser;

    public UserServiceImpl(
            UserRepository repository,
            UserMapper mapper,
            DepartmentRepository departmentRepository,
            TicketRepository ticketRepository,
            PasswordEncoder passwordEncoder,
            CurrentUser currentUser
    ) {
        this.repository = repository;
        this.mapper = mapper;
        this.departmentRepository = departmentRepository;
        this.ticketRepository = ticketRepository;
        this.passwordEncoder = passwordEncoder;
        this.currentUser = currentUser;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<UserResponse> getAllUsers(int page, int size) {
        Page<User> users = repository.findAll(
                PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "id"))
        );
        return PageResponse.of(users.map(this::toResponse));
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserResponse> getAgents() {
        return repository.findAllByRoleAndEnabledTrueOrderByFullNameAsc(UserRole.AGENT)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getUserById(Long id) {
        return toResponse(findUser(id));
    }

    @Override
    @Transactional
    public UserResponse createUser(UserCreateRequest createRequest) {
        String email = normalizeEmail(createRequest.email());
        if (repository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException(
                    "Пользователь с электронной почтой %s уже существует".formatted(email)
            );
        }
        Department department = findDepartment(createRequest.departmentId());

        User user = mapper.toEntity(createRequest);
        user.setFullName(createRequest.fullName().trim());
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(createRequest.password()));
        user.setDepartment(department);
        user.setTicketLimit(10);
        user.setEnabled(true);

        return toResponse(repository.save(user));
    }

    @Override
    @Transactional
    public UserResponse updateUser(Long id, UserUpdateRequest updateRequest) {
        User user = findUser(id);

        if (updateRequest.fullName() != null) {
            String fullName = updateRequest.fullName().trim();
            if (!StringUtils.hasText(fullName)) {
                throw new BadRequestException("Полное имя не может быть пустым");
            }
            user.setFullName(fullName);
        }

        if (updateRequest.email() != null) {
            String email = normalizeEmail(updateRequest.email());
            if (!email.equalsIgnoreCase(user.getEmail())
                    && repository.existsByEmailIgnoreCase(email)) {
                throw new ConflictException(
                        "Пользователь с электронной почтой %s уже существует".formatted(email)
                );
            }
            if (!email.equals(user.getEmail())) {
                user.setEmail(email);
                user.setTokenVersion(user.getTokenVersion() + 1);
            }
        }

        boolean roleChanged = updateRequest.role() != null
                && updateRequest.role() != user.getRole();
        boolean disabling = Boolean.FALSE.equals(updateRequest.enabled()) && user.isEnabled();

        if (roleChanged || disabling) {
            User actor = currentUser.get();
            if (actor.getId().equals(user.getId())) {
                throw new ConflictException(
                        "Нельзя изменить собственную роль или заблокировать собственную учётную запись"
                );
            }
            if (user.getRole() == UserRole.ADMIN
                    && repository.countByRoleAndEnabledTrue(UserRole.ADMIN) <= 1) {
                throw new ConflictException(LAST_ADMIN_MESSAGE);
            }
            if (user.getRole() == UserRole.AGENT && hasActiveTickets(user)
                    && (roleChanged || disabling)) {
                throw new ConflictException(
                        "Нельзя изменить роль или заблокировать специалиста с активными заявками"
                );
            }
        }

        if (updateRequest.role() != null) {
            user.setRole(updateRequest.role());
        }

        if (updateRequest.enabled() != null) {
            user.setEnabled(updateRequest.enabled());
        }

        if (updateRequest.departmentId() != null) {
            user.setDepartment(findDepartment(updateRequest.departmentId()));
        }

        return toResponse(user);
    }

    @Override
    @Transactional
    public UserResponse updateLimits(Long id, UserLimitsRequest request) {
        User user = findUser(id);

        if (user.getRole() != UserRole.AGENT) {
            throw new ConflictException("Лимиты применяются только к специалистам поддержки");
        }

        user.setTicketLimit(request.ticketLimit());
        user.setTimeLimitHours(request.timeLimitHours());
        return toResponse(user);
    }

    @Override
    @Transactional
    public void deleteUser(Long id) {
        User user = findUser(id);
        User actor = currentUser.get();

        if (actor.getId().equals(user.getId())) {
            throw new ConflictException("Нельзя заблокировать собственную учётную запись");
        }
        if (user.getRole() == UserRole.ADMIN
                && repository.countByRoleAndEnabledTrue(UserRole.ADMIN) <= 1) {
            throw new ConflictException(LAST_ADMIN_MESSAGE);
        }
        if (hasActiveTickets(user)) {
            throw new ConflictException(
                    "Нельзя заблокировать пользователя с активными заявками"
            );
        }

        user.setEnabled(false);
    }

    @Override
    @Transactional
    public void changePassword(UserPasswordChangeRequest request) {
        User user = currentUser.get();

        if (!passwordEncoder.matches(request.currentPassword(), user.getPassword())) {
            throw new BadRequestException("Неверный текущий пароль");
        }

        user.setPassword(passwordEncoder.encode(request.newPassword()));
        user.setTokenVersion(user.getTokenVersion() + 1);
    }

    private boolean hasActiveTickets(User user) {
        return ticketRepository.countByAssigneeIdAndStatusIn(
                user.getId(), AgentCapacityPolicy.ACTIVE_STATUSES
        ) > 0;
    }

    private String normalizeEmail(String email) {
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            throw new BadRequestException("Электронная почта не может быть пустой");
        }
        return normalized;
    }

    private User findUser(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new NotFoundException(
                        "Не найден пользователь с ID %d".formatted(id)
                ));
    }

    private Department findDepartment(Long departmentId) {
        return departmentRepository.findById(departmentId)
                .orElseThrow(() -> new NotFoundException(
                        "Не найден департамент с ID %d".formatted(departmentId)
                ));
    }

    private UserResponse toResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole(),
                user.isEnabled(),
                user.getDepartment().getName(),
                user.getTicketLimit(),
                user.getTimeLimitHours()
        );
    }
}
