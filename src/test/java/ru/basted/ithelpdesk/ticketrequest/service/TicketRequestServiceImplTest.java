package ru.basted.ithelpdesk.ticketrequest.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import ru.basted.ithelpdesk.category.entity.Category;
import ru.basted.ithelpdesk.core.exception.BadRequestException;
import ru.basted.ithelpdesk.core.exception.ConflictException;
import ru.basted.ithelpdesk.core.model.BaseEntity;
import ru.basted.ithelpdesk.core.security.CurrentUser;
import ru.basted.ithelpdesk.department.entity.Department;
import ru.basted.ithelpdesk.ticket.entity.Ticket;
import ru.basted.ithelpdesk.ticket.entity.TicketDeadlineExtension;
import ru.basted.ithelpdesk.ticket.entity.TicketStatus;
import ru.basted.ithelpdesk.ticket.repository.TicketDeadlineExtensionRepository;
import ru.basted.ithelpdesk.ticket.repository.TicketRepository;
import ru.basted.ithelpdesk.ticket.service.AgentCapacityPolicy;
import ru.basted.ithelpdesk.ticketrequest.dto.TicketRequestCreateRequest;
import ru.basted.ithelpdesk.ticketrequest.dto.TicketRequestDecisionRequest;
import ru.basted.ithelpdesk.ticketrequest.entity.TicketRequest;
import ru.basted.ithelpdesk.ticketrequest.entity.TicketRequestStatus;
import ru.basted.ithelpdesk.ticketrequest.entity.TicketRequestType;
import ru.basted.ithelpdesk.ticketrequest.mapper.TicketRequestMapper;
import ru.basted.ithelpdesk.ticketrequest.repository.TicketRequestRepository;
import ru.basted.ithelpdesk.user.entity.User;
import ru.basted.ithelpdesk.user.entity.UserRole;
import ru.basted.ithelpdesk.user.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class TicketRequestServiceImplTest {
    @Mock
    private TicketRequestRepository repository;
    @Mock
    private TicketRepository ticketRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private TicketDeadlineExtensionRepository deadlineExtensionRepository;
    @Mock
    private TicketRequestMapper mapper;
    @Mock
    private CurrentUser currentUser;
    @Mock
    private AgentCapacityPolicy capacityPolicy;

    private TicketRequestServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new TicketRequestServiceImpl(
                repository, ticketRepository, userRepository, deadlineExtensionRepository,
                mapper, currentUser, capacityPolicy, 24
        );
    }

    @Test
    void assignedAgentCreatesReleaseRequest() {
        User agent = user(2L, UserRole.AGENT);
        Ticket ticket = ticket(TicketStatus.IN_PROGRESS, user(1L, UserRole.EMPLOYEE), agent);

        when(ticketRepository.findById(1L)).thenReturn(Optional.of(ticket));
        when(currentUser.get()).thenReturn(agent);
        when(repository.existsByTicketIdAndStatus(1L, TicketRequestStatus.PENDING)).thenReturn(false);
        when(mapper.toEntity(any(TicketRequestCreateRequest.class))).thenAnswer(invocation -> {
            TicketRequestCreateRequest dto = invocation.getArgument(0);
            TicketRequest request = new TicketRequest();
            request.setType(dto.type());
            request.setReason(dto.reason());
            return request;
        });
        when(repository.saveAndFlush(any(TicketRequest.class))).thenAnswer(invocation -> {
            TicketRequest request = invocation.getArgument(0);
            setId(request, 10L);
            return request;
        });

        var response = service.createRequest(
                1L, new TicketRequestCreateRequest(TicketRequestType.RELEASE, "Нужна помощь", null)
        );

        assertEquals(TicketRequestStatus.PENDING, response.status());
        assertEquals(TicketRequestType.RELEASE, response.type());
    }

    @Test
    void approvedReleaseReturnsTicketToQueue() {
        User agent = user(2L, UserRole.AGENT);
        User manager = user(5L, UserRole.MANAGER);
        Ticket ticket = ticket(TicketStatus.IN_PROGRESS, user(1L, UserRole.EMPLOYEE), agent);
        TicketRequest request = request(TicketRequestType.RELEASE, agent, null, ticket);

        when(repository.findById(10L)).thenReturn(Optional.of(request));
        when(currentUser.get()).thenReturn(manager);

        service.decide(10L, new TicketRequestDecisionRequest(TicketRequestStatus.APPROVED, "Согласовано", null));

        assertEquals(TicketStatus.NEW, ticket.getStatus());
        assertNull(ticket.getAssignee());
        assertEquals(TicketRequestStatus.APPROVED, request.getStatus());
    }

    @Test
    void approvedReassignAssignsTargetAgent() {
        User requester = user(2L, UserRole.AGENT);
        User target = user(3L, UserRole.AGENT);
        User manager = user(5L, UserRole.MANAGER);
        Ticket ticket = ticket(TicketStatus.IN_PROGRESS, user(1L, UserRole.EMPLOYEE), requester);
        TicketRequest request = request(TicketRequestType.REASSIGN, requester, target, ticket);

        when(repository.findById(10L)).thenReturn(Optional.of(request));
        when(currentUser.get()).thenReturn(manager);

        service.decide(10L, new TicketRequestDecisionRequest(TicketRequestStatus.APPROVED, null, null));

        assertEquals(TicketStatus.IN_PROGRESS, ticket.getStatus());
        assertEquals(3L, ticket.getAssignee().getId());
        verify(capacityPolicy).checkCanAssign(target);
    }

    @Test
    void duplicatePendingRequestIsRejectedByDatabaseConstraint() {
        User agent = user(2L, UserRole.AGENT);
        Ticket ticket = ticket(TicketStatus.IN_PROGRESS, user(1L, UserRole.EMPLOYEE), agent);

        when(ticketRepository.findById(1L)).thenReturn(Optional.of(ticket));
        when(currentUser.get()).thenReturn(agent);
        when(repository.existsByTicketIdAndStatus(1L, TicketRequestStatus.PENDING)).thenReturn(false);
        when(mapper.toEntity(any(TicketRequestCreateRequest.class))).thenAnswer(invocation -> {
            TicketRequestCreateRequest dto = invocation.getArgument(0);
            TicketRequest request = new TicketRequest();
            request.setType(dto.type());
            request.setReason(dto.reason());
            return request;
        });
        when(repository.saveAndFlush(any(TicketRequest.class)))
                .thenThrow(new DataIntegrityViolationException("ux_ticket_requests_one_pending"));

        assertThrows(
                ConflictException.class,
                () -> service.createRequest(
                        1L,
                        new TicketRequestCreateRequest(
                                TicketRequestType.RELEASE, "Нужна помощь", null
                        )
                )
        );
    }

    @Test
    void approvedReassignProlongsOverdueTicket() {
        User requester = user(2L, UserRole.AGENT);
        User target = user(3L, UserRole.AGENT);
        target.setTimeLimitHours(8);
        User manager = user(5L, UserRole.MANAGER);
        Ticket ticket = ticket(TicketStatus.IN_PROGRESS, user(1L, UserRole.EMPLOYEE), requester);
        ticket.setCreatedAt(Instant.now().minus(Duration.ofHours(10)));
        TicketRequest request = request(TicketRequestType.REASSIGN, requester, target, ticket);

        when(repository.findById(10L)).thenReturn(Optional.of(request));
        when(currentUser.get()).thenReturn(manager);

        service.decide(
                10L,
                new TicketRequestDecisionRequest(TicketRequestStatus.APPROVED, null, null)
        );

        assertTrue(ticket.getExtensionHours() >= 10);
        verify(deadlineExtensionRepository).save(any(TicketDeadlineExtension.class));
        assertEquals(3L, ticket.getAssignee().getId());
    }

    @Test
    void approvedReassignWithoutTargetUsesManagerChoice() {
        User requester = user(2L, UserRole.AGENT);
        User target = user(3L, UserRole.AGENT);
        User manager = user(5L, UserRole.MANAGER);
        Ticket ticket = ticket(TicketStatus.IN_PROGRESS, user(1L, UserRole.EMPLOYEE), requester);
        TicketRequest request = request(TicketRequestType.REASSIGN, requester, null, ticket);

        when(repository.findById(10L)).thenReturn(Optional.of(request));
        when(currentUser.get()).thenReturn(manager);
        when(userRepository.findById(3L)).thenReturn(Optional.of(target));

        service.decide(10L, new TicketRequestDecisionRequest(TicketRequestStatus.APPROVED, null, 3L));

        assertEquals(TicketStatus.IN_PROGRESS, ticket.getStatus());
        assertEquals(3L, ticket.getAssignee().getId());
        assertEquals(3L, request.getTargetAssignee().getId());
        verify(capacityPolicy).checkCanAssign(target);
    }

    @Test
    void approvedReassignWithoutAnyTargetThrowsConflict() {
        User requester = user(2L, UserRole.AGENT);
        User manager = user(5L, UserRole.MANAGER);
        Ticket ticket = ticket(TicketStatus.IN_PROGRESS, user(1L, UserRole.EMPLOYEE), requester);
        TicketRequest request = request(TicketRequestType.REASSIGN, requester, null, ticket);

        when(repository.findById(10L)).thenReturn(Optional.of(request));
        when(currentUser.get()).thenReturn(manager);

        assertThrows(
                ConflictException.class,
                () -> service.decide(
                        10L, new TicketRequestDecisionRequest(TicketRequestStatus.APPROVED, null, null)
                )
        );
    }

    @Test
    void decisionWithPendingStatusIsBadRequest() {
        User requester = user(2L, UserRole.AGENT);
        Ticket ticket = ticket(TicketStatus.IN_PROGRESS, user(1L, UserRole.EMPLOYEE), requester);
        TicketRequest request = request(TicketRequestType.RELEASE, requester, null, ticket);

        when(repository.findById(10L)).thenReturn(Optional.of(request));

        assertThrows(
                BadRequestException.class,
                () -> service.decide(
                        10L, new TicketRequestDecisionRequest(TicketRequestStatus.PENDING, null, null)
                )
        );
    }

    @Test
    void requesterCanCancelPendingRequest() {
        User agent = user(2L, UserRole.AGENT);
        Ticket ticket = ticket(TicketStatus.IN_PROGRESS, user(1L, UserRole.EMPLOYEE), agent);
        TicketRequest request = request(TicketRequestType.RELEASE, agent, null, ticket);

        when(repository.findById(10L)).thenReturn(Optional.of(request));
        when(currentUser.get()).thenReturn(agent);

        var response = service.cancel(10L);

        assertEquals(TicketRequestStatus.CANCELLED, response.status());
        assertEquals(TicketRequestStatus.CANCELLED, request.getStatus());
        assertNotNull(request.getDecidedAt());
    }

    @Test
    void foreignAgentCannotCancelPendingRequest() {
        User requester = user(2L, UserRole.AGENT);
        User ticketOuter = user(3L, UserRole.AGENT);
        Ticket ticket = ticket(TicketStatus.IN_PROGRESS, user(1L, UserRole.EMPLOYEE), requester);
        TicketRequest request = request(TicketRequestType.RELEASE, requester, null, ticket);

        when(repository.findById(10L)).thenReturn(Optional.of(request));
        when(currentUser.get()).thenReturn(ticketOuter);

        assertThrows(ConflictException.class, () -> service.cancel(10L));
        assertEquals(TicketRequestStatus.PENDING, request.getStatus());
    }

    @Test
    void rejectedRequestDoesNotChangeTicket() {
        User requester = user(2L, UserRole.AGENT);
        User manager = user(5L, UserRole.MANAGER);
        Ticket ticket = ticket(TicketStatus.IN_PROGRESS, user(1L, UserRole.EMPLOYEE), requester);
        TicketRequest request = request(TicketRequestType.RELEASE, requester, null, ticket);

        when(repository.findById(10L)).thenReturn(Optional.of(request));
        when(currentUser.get()).thenReturn(manager);

        service.decide(10L, new TicketRequestDecisionRequest(TicketRequestStatus.REJECTED, "Нет оснований", null));

        assertEquals(TicketStatus.IN_PROGRESS, ticket.getStatus());
        assertEquals(2L, ticket.getAssignee().getId());
        assertEquals(TicketRequestStatus.REJECTED, request.getStatus());
    }

    private TicketRequest request(
            TicketRequestType type,
            User requester,
            User target,
            Ticket ticket
    ) {
        TicketRequest request = new TicketRequest();
        setId(request, 10L);
        request.setType(type);
        request.setStatus(TicketRequestStatus.PENDING);
        request.setReason("Обоснование");
        request.setCreatedAt(Instant.now());
        request.setRequester(requester);
        request.setTargetAssignee(target);
        request.setTicket(ticket);
        return request;
    }

    private Ticket ticket(TicketStatus status, User creator, User assignee) {
        Ticket ticket = new Ticket();
        setId(ticket, 1L);
        ticket.setTitle("Заявка");
        ticket.setDescription("Описание");
        ticket.setStatus(status);
        ticket.setCreatedAt(Instant.now());
        ticket.setCreator(creator);
        ticket.setAssignee(assignee);
        ticket.setCategory(new Category());
        return ticket;
    }

    private User user(Long id, UserRole role) {
        User user = new User();
        setId(user, id);
        user.setFullName("Пользователь " + id);
        user.setEmail("user" + id + "@company.ru");
        user.setRole(role);
        user.setDepartment(department());
        return user;
    }

    private Department department() {
        Department department = new Department();
        setId(department, 1L);
        department.setName("IT Service Desk");
        return department;
    }

    private void setId(BaseEntity entity, Long id) {
        try {
            Field field = BaseEntity.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(entity, id);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
