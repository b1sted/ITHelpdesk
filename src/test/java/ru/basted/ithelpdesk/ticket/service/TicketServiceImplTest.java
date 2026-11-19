package ru.basted.ithelpdesk.ticket.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import ru.basted.ithelpdesk.category.entity.Category;
import ru.basted.ithelpdesk.category.repository.CategoryRepository;
import ru.basted.ithelpdesk.core.exception.BadRequestException;
import ru.basted.ithelpdesk.core.exception.ConflictException;
import ru.basted.ithelpdesk.core.exception.NotFoundException;
import ru.basted.ithelpdesk.core.model.BaseEntity;
import ru.basted.ithelpdesk.core.security.CurrentUser;
import ru.basted.ithelpdesk.department.entity.Department;
import ru.basted.ithelpdesk.message.service.MessageService;
import ru.basted.ithelpdesk.ticket.dto.TicketDeadlineExtensionRequest;
import ru.basted.ithelpdesk.ticket.dto.TicketStatusChangeRequest;
import ru.basted.ithelpdesk.ticket.entity.Ticket;
import ru.basted.ithelpdesk.ticket.entity.TicketClosure;
import ru.basted.ithelpdesk.ticket.entity.TicketDeadlineExtension;
import ru.basted.ithelpdesk.ticket.entity.TicketReopening;
import ru.basted.ithelpdesk.ticket.entity.TicketStatus;
import ru.basted.ithelpdesk.ticket.mapper.TicketMapper;
import ru.basted.ithelpdesk.ticket.repository.TicketClosureRepository;
import ru.basted.ithelpdesk.ticket.repository.TicketDeadlineExtensionRepository;
import ru.basted.ithelpdesk.ticket.repository.TicketReopeningRepository;
import ru.basted.ithelpdesk.ticket.repository.TicketRepository;
import ru.basted.ithelpdesk.ticket.service.AgentCapacityPolicy;
import ru.basted.ithelpdesk.ticketrequest.entity.TicketRequestStatus;
import ru.basted.ithelpdesk.ticketrequest.entity.TicketRequestType;
import ru.basted.ithelpdesk.ticketrequest.repository.TicketRequestRepository;
import ru.basted.ithelpdesk.user.entity.User;
import ru.basted.ithelpdesk.user.entity.UserRole;
import ru.basted.ithelpdesk.user.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class TicketServiceImplTest {
    @Mock
    private TicketRepository repository;
    @Mock
    private TicketDeadlineExtensionRepository extensionRepository;
    @Mock
    private TicketClosureRepository closureRepository;
    @Mock
    private TicketReopeningRepository reopeningRepository;
    @Mock
    private TicketRequestRepository ticketRequestRepository;
    @Mock
    private TicketMapper mapper;
    @Mock
    private CategoryRepository categoryRepository;
    @Mock
    private MessageService messageService;
    @Mock
    private CurrentUser currentUser;
    @Mock
    private UserRepository userRepository;

    private TicketServiceImpl service;

    @BeforeEach
    void setUp() {
        lenient().when(userRepository.lockById(any()))
                .thenAnswer(invocation -> Optional.of(invocation.getArgument(0)));
        service = new TicketServiceImpl(
                repository, extensionRepository, closureRepository, reopeningRepository,
                ticketRequestRepository, mapper, categoryRepository, messageService, currentUser,
                new AgentCapacityPolicy(repository, userRepository), 24
        );
    }

    @Test
    void authorCanReopenResolvedTicketWithReason() {
        User author = user(1L, UserRole.EMPLOYEE);
        Ticket ticket = ticket(TicketStatus.RESOLVED, author, user(2L, UserRole.AGENT));
        when(repository.findById(1L)).thenReturn(Optional.of(ticket));
        when(currentUser.get()).thenReturn(author);

        var response = service.changeStatus(
                1L, new TicketStatusChangeRequest(TicketStatus.IN_PROGRESS, "Проблема повторяется")
        );

        assertEquals(TicketStatus.IN_PROGRESS, response.status());
        assertEquals(TicketStatus.IN_PROGRESS, ticket.getStatus());
        ArgumentCaptor<TicketReopening> captor = ArgumentCaptor.forClass(TicketReopening.class);
        verify(reopeningRepository).save(captor.capture());
        assertEquals("Проблема повторяется", captor.getValue().getReason());
        assertEquals(1L, captor.getValue().getReopenedBy().getId());
    }

    @Test
    void reopenWithoutReasonThrowsConflict() {
        User author = user(1L, UserRole.EMPLOYEE);
        Ticket ticket = ticket(TicketStatus.RESOLVED, author, user(2L, UserRole.AGENT));
        when(repository.findById(1L)).thenReturn(Optional.of(ticket));
        when(currentUser.get()).thenReturn(author);

        assertThrows(
                ConflictException.class,
                () -> service.changeStatus(
                        1L, new TicketStatusChangeRequest(TicketStatus.IN_PROGRESS, " ")
                )
        );
        verify(repository, never()).save(any(Ticket.class));
    }

    @Test
    void changingTicketToNewStatusIsBadRequest() {
        User author = user(1L, UserRole.EMPLOYEE);
        Ticket ticket = ticket(TicketStatus.NEW, author, null);
        when(repository.findById(1L)).thenReturn(Optional.of(ticket));
        when(currentUser.get()).thenReturn(author);

        assertThrows(
                BadRequestException.class,
                () -> service.changeStatus(
                        1L, new TicketStatusChangeRequest(TicketStatus.NEW, null)
                )
        );
    }

    @Test
    void agentCannotResolveForeignTicket() {
        User assignee = user(2L, UserRole.AGENT);
        Ticket ticket = ticket(TicketStatus.IN_PROGRESS, user(1L, UserRole.EMPLOYEE), assignee);
        when(repository.findById(1L)).thenReturn(Optional.of(ticket));
        when(currentUser.get()).thenReturn(user(3L, UserRole.AGENT));

        assertThrows(
                ConflictException.class,
                () -> service.changeStatus(
                        1L, new TicketStatusChangeRequest(TicketStatus.RESOLVED, null)
                )
        );
    }

    @Test
    void assignedAgentClosesActiveTicketWithReason() {
        User agent = user(2L, UserRole.AGENT);
        Ticket ticket = ticket(TicketStatus.IN_PROGRESS, user(1L, UserRole.EMPLOYEE), agent);
        when(repository.findById(1L)).thenReturn(Optional.of(ticket));
        when(currentUser.get()).thenReturn(agent);

        var response = service.changeStatus(
                1L,
                new TicketStatusChangeRequest(
                        TicketStatus.CLOSED, "Оборудование не подлежит ремонту"
                )
        );

        assertEquals(TicketStatus.CLOSED, response.status());
        assertNotNull(ticket.getClosedAt());
        ArgumentCaptor<TicketClosure> captor = ArgumentCaptor.forClass(TicketClosure.class);
        verify(closureRepository).save(captor.capture());
        TicketClosure closure = captor.getValue();
        assertEquals("Оборудование не подлежит ремонту", closure.getReason());
        assertEquals(2L, closure.getClosedBy().getId());
        assertEquals(1L, closure.getTicket().getId());
    }

    @Test
    void agentCannotCloseTicketWithoutReason() {
        User agent = user(2L, UserRole.AGENT);
        Ticket ticket = ticket(TicketStatus.WAITING_USER, user(1L, UserRole.EMPLOYEE), agent);
        when(repository.findById(1L)).thenReturn(Optional.of(ticket));
        when(currentUser.get()).thenReturn(agent);

        assertThrows(
                BadRequestException.class,
                () -> service.changeStatus(
                        1L, new TicketStatusChangeRequest(TicketStatus.CLOSED, "  ")
                )
        );
        assertEquals(TicketStatus.WAITING_USER, ticket.getStatus());
        verify(closureRepository, never()).save(any(TicketClosure.class));
    }

    @Test
    void agentCannotCloseForeignTicket() {
        User agent = user(2L, UserRole.AGENT);
        Ticket ticket = ticket(TicketStatus.IN_PROGRESS, user(1L, UserRole.EMPLOYEE), agent);
        when(repository.findById(1L)).thenReturn(Optional.of(ticket));
        when(currentUser.get()).thenReturn(user(3L, UserRole.AGENT));

        assertThrows(
                ConflictException.class,
                () -> service.changeStatus(
                        1L, new TicketStatusChangeRequest(TicketStatus.CLOSED, "Невозможно выполнить")
                )
        );
        verify(closureRepository, never()).save(any(TicketClosure.class));
    }

    @Test
    void agentCannotCloseResolvedTicket() {
        User agent = user(2L, UserRole.AGENT);
        Ticket ticket = ticket(TicketStatus.RESOLVED, user(1L, UserRole.EMPLOYEE), agent);
        when(repository.findById(1L)).thenReturn(Optional.of(ticket));
        when(currentUser.get()).thenReturn(agent);

        assertThrows(
                ConflictException.class,
                () -> service.changeStatus(
                        1L, new TicketStatusChangeRequest(TicketStatus.CLOSED, "Невозможно выполнить")
                )
        );
        verify(closureRepository, never()).save(any(TicketClosure.class));
    }

    @Test
    void authorClosesResolvedTicketWithoutClosureRecord() {
        User author = user(1L, UserRole.EMPLOYEE);
        Ticket ticket = ticket(TicketStatus.RESOLVED, author, user(2L, UserRole.AGENT));
        when(repository.findById(1L)).thenReturn(Optional.of(ticket));
        when(currentUser.get()).thenReturn(author);

        var response = service.changeStatus(
                1L, new TicketStatusChangeRequest(TicketStatus.CLOSED, null)
        );

        assertEquals(TicketStatus.CLOSED, response.status());
        assertNotNull(ticket.getClosedAt());
        verify(closureRepository, never()).save(any(TicketClosure.class));
    }

    @Test
    void assignTicketSetsCurrentAgent() {
        User agent = user(2L, UserRole.AGENT);
        Ticket assigned = ticket(TicketStatus.IN_PROGRESS, user(1L, UserRole.EMPLOYEE), agent);
        when(repository.claimIfCapacityAvailable(1L, 2L, 10)).thenReturn(1);
        when(repository.findById(1L)).thenReturn(Optional.of(assigned));
        when(currentUser.get()).thenReturn(agent);

        var response = service.assignTicket(1L);

        assertEquals(TicketStatus.IN_PROGRESS, response.status());
        assertEquals(2L, response.assignee().id());
        verify(userRepository).lockById(2L);
    }

    @Test
    void agentCannotAssignTicketBeyondLimit() {
        User agent = user(2L, UserRole.AGENT);
        agent.setTicketLimit(1);
        Ticket ticket = ticket(TicketStatus.NEW, user(1L, UserRole.EMPLOYEE), null);
        when(repository.claimIfCapacityAvailable(1L, 2L, 1)).thenReturn(0);
        when(repository.findById(1L)).thenReturn(Optional.of(ticket));
        when(repository.countByAssigneeIdAndStatusIn(2L, AgentCapacityPolicy.ACTIVE_STATUSES))
                .thenReturn(1L);
        when(currentUser.get()).thenReturn(agent);

        assertThrows(ConflictException.class, () -> service.assignTicket(1L));
        verify(repository, never()).save(any(Ticket.class));
    }

    @Test
    void assignTicketFailsWhenStatusChangedConcurrently() {
        User agent = user(2L, UserRole.AGENT);
        Ticket ticket = ticket(TicketStatus.IN_PROGRESS, user(1L, UserRole.EMPLOYEE), user(3L, UserRole.AGENT));
        when(repository.claimIfCapacityAvailable(1L, 2L, 10)).thenReturn(0);
        when(repository.findById(1L)).thenReturn(Optional.of(ticket));
        when(currentUser.get()).thenReturn(agent);

        assertThrows(ConflictException.class, () -> service.assignTicket(1L));
    }

    @Test
    void assignedOldTicketIsMarkedOverdue() {
        User agent = user(2L, UserRole.AGENT);
        Ticket ticket = ticket(TicketStatus.IN_PROGRESS, user(1L, UserRole.EMPLOYEE), agent);
        ticket.setCreatedAt(LocalDateTime.now().minusHours(30));
        when(repository.claimIfCapacityAvailable(1L, 2L, 10)).thenReturn(1);
        when(repository.findById(1L)).thenReturn(Optional.of(ticket));
        when(currentUser.get()).thenReturn(agent);

        var response = service.assignTicket(1L);

        assertEquals(true, response.overdue());
    }

    @Test
    void claimingOverdueReleasedTicketProlongsDeadline() {
        User agent = user(2L, UserRole.AGENT);
        Ticket ticket = ticket(TicketStatus.IN_PROGRESS, user(1L, UserRole.EMPLOYEE), agent);
        ticket.setCreatedAt(LocalDateTime.now().minusHours(30));
        when(repository.claimIfCapacityAvailable(1L, 2L, 10)).thenReturn(1);
        when(repository.findById(1L)).thenReturn(Optional.of(ticket));
        when(currentUser.get()).thenReturn(agent);
        when(ticketRequestRepository.existsByTicketIdAndTypeAndStatus(
                1L, TicketRequestType.RELEASE, TicketRequestStatus.APPROVED
        )).thenReturn(true);

        var response = service.assignTicket(1L);

        assertEquals(false, response.overdue());
        assertTrue(ticket.getExtensionHours() >= 30);
        assertTrue(Duration.between(LocalDateTime.now(), response.dueAt()).toHours() >= 23);
        ArgumentCaptor<TicketDeadlineExtension> captor =
                ArgumentCaptor.forClass(TicketDeadlineExtension.class);
        verify(extensionRepository).save(captor.capture());
        TicketDeadlineExtension extension = captor.getValue();
        assertEquals(ticket.getExtensionHours(), extension.getHours());
        assertEquals(
                "Автоматическое продление срока после отказа предыдущего специалиста",
                extension.getReason()
        );
        assertEquals(2L, extension.getCreatedBy().getId());
    }

    @Test
    void claimingReleasedTicketProlongsDeadlineUsingClaimingAgentLimit() {
        User agent = user(2L, UserRole.AGENT);
        agent.setTimeLimitHours(8);
        Ticket ticket = ticket(TicketStatus.IN_PROGRESS, user(1L, UserRole.EMPLOYEE), agent);
        ticket.setCreatedAt(LocalDateTime.now().minusHours(10));
        when(repository.claimIfCapacityAvailable(1L, 2L, 10)).thenReturn(1);
        when(repository.findById(1L)).thenReturn(Optional.of(ticket));
        when(currentUser.get()).thenReturn(agent);
        when(ticketRequestRepository.existsByTicketIdAndTypeAndStatus(
                1L, TicketRequestType.RELEASE, TicketRequestStatus.APPROVED
        )).thenReturn(true);

        var response = service.assignTicket(1L);

        assertFalse(response.overdue());
        assertTrue(ticket.getExtensionHours() >= 10);
        verify(extensionRepository).save(any(TicketDeadlineExtension.class));
    }

    @Test
    void claimingOverdueTicketWithoutReleaseDoesNotProlongDeadline() {
        User agent = user(2L, UserRole.AGENT);
        Ticket ticket = ticket(TicketStatus.IN_PROGRESS, user(1L, UserRole.EMPLOYEE), agent);
        ticket.setCreatedAt(LocalDateTime.now().minusHours(30));
        when(repository.claimIfCapacityAvailable(1L, 2L, 10)).thenReturn(1);
        when(repository.findById(1L)).thenReturn(Optional.of(ticket));
        when(currentUser.get()).thenReturn(agent);
        when(ticketRequestRepository.existsByTicketIdAndTypeAndStatus(
                1L, TicketRequestType.RELEASE, TicketRequestStatus.APPROVED
        )).thenReturn(false);

        var response = service.assignTicket(1L);

        assertEquals(true, response.overdue());
        assertEquals(0, ticket.getExtensionHours());
        verify(extensionRepository, never()).save(any(TicketDeadlineExtension.class));
    }

    @Test
    void claimingReleasedTicketThatIsNotOverdueDoesNotProlongDeadline() {
        User agent = user(2L, UserRole.AGENT);
        Ticket ticket = ticket(TicketStatus.IN_PROGRESS, user(1L, UserRole.EMPLOYEE), agent);
        ticket.setCreatedAt(LocalDateTime.now().minusHours(2));
        when(repository.claimIfCapacityAvailable(1L, 2L, 10)).thenReturn(1);
        when(repository.findById(1L)).thenReturn(Optional.of(ticket));
        when(currentUser.get()).thenReturn(agent);

        var response = service.assignTicket(1L);

        assertEquals(false, response.overdue());
        assertEquals(0, ticket.getExtensionHours());
        verify(ticketRequestRepository, never())
                .existsByTicketIdAndTypeAndStatus(any(), any(), any());
        verify(extensionRepository, never()).save(any(TicketDeadlineExtension.class));
    }

    @Test
    void automaticProlongationAccountsForExistingExtensionHours() {
        User agent = user(2L, UserRole.AGENT);
        Ticket ticket = ticket(TicketStatus.IN_PROGRESS, user(1L, UserRole.EMPLOYEE), agent);
        ticket.setCreatedAt(LocalDateTime.now().minusHours(30));
        ticket.setExtensionHours(5);
        when(repository.claimIfCapacityAvailable(1L, 2L, 10)).thenReturn(1);
        when(repository.findById(1L)).thenReturn(Optional.of(ticket));
        when(currentUser.get()).thenReturn(agent);
        when(ticketRequestRepository.existsByTicketIdAndTypeAndStatus(
                1L, TicketRequestType.RELEASE, TicketRequestStatus.APPROVED
        )).thenReturn(true);

        var response = service.assignTicket(1L);

        assertEquals(false, response.overdue());
        assertTrue(ticket.getExtensionHours() >= 30);
        assertTrue(Duration.between(LocalDateTime.now(), response.dueAt()).toHours() >= 23);
    }

    @Test
    void waitingForUserTicketIsNotOverdue() {
        User agent = user(2L, UserRole.AGENT);
        Ticket ticket = ticket(TicketStatus.WAITING_USER, user(1L, UserRole.EMPLOYEE), agent);
        ticket.setCreatedAt(LocalDateTime.now().minusHours(30));
        when(repository.findById(1L)).thenReturn(Optional.of(ticket));
        when(currentUser.get()).thenReturn(agent);
        when(messageService.getMessagesForTicket(1L)).thenReturn(List.of());
        when(extensionRepository.findAllByTicketIdOrderByCreatedAtAsc(1L)).thenReturn(List.of());

        var response = service.getTicketDetails(1L);

        assertEquals(false, response.overdue());
    }

    @Test
    void assignedAgentExtendsDeadline() {
        User agent = user(2L, UserRole.AGENT);
        Ticket ticket = ticket(TicketStatus.IN_PROGRESS, user(1L, UserRole.EMPLOYEE), agent);
        when(repository.findById(1L)).thenReturn(Optional.of(ticket));
        when(currentUser.get()).thenReturn(agent);
        when(extensionRepository.findAllByTicketIdOrderByCreatedAtAsc(1L)).thenReturn(List.of());

        var response = service.extendDeadline(
                1L, new TicketDeadlineExtensionRequest(12, "Ожидается согласование доступа")
        );

        assertEquals(12, response.extensionHours());
        assertEquals(36, java.time.Duration.between(ticket.getCreatedAt(), response.dueAt()).toHours());
        verify(extensionRepository).save(any());
    }

    @Test
    void employeeCannotExtendDeadline() {
        User author = user(1L, UserRole.EMPLOYEE);
        Ticket ticket = ticket(TicketStatus.IN_PROGRESS, author, user(2L, UserRole.AGENT));
        when(repository.findById(1L)).thenReturn(Optional.of(ticket));
        when(currentUser.get()).thenReturn(author);

        assertThrows(
                ConflictException.class,
                () -> service.extendDeadline(
                        1L, new TicketDeadlineExtensionRequest(12, "Нужно больше времени")
                )
        );
    }

    @Test
    void employeeSeesOnlyOwnTickets() {
        User employee = user(7L, UserRole.EMPLOYEE);
        Ticket ticket = ticket(TicketStatus.NEW, employee, null);
        when(currentUser.get()).thenReturn(employee);
        when(repository.findAllByCreatorIdOrderByCreatedAtDesc(7L))
                .thenReturn(List.of(ticket));

        var tickets = service.getAllTickets(null);

        assertEquals(1, tickets.size());
        verify(repository).findAllByCreatorIdOrderByCreatedAtDesc(7L);
        verify(repository, never()).findAllByOrderByCreatedAtDesc();
    }

    @Test
    void employeeCannotReadForeignTicketDetails() {
        Ticket ticket = ticket(TicketStatus.NEW, user(1L, UserRole.EMPLOYEE), null);
        when(repository.findById(1L)).thenReturn(Optional.of(ticket));
        when(currentUser.get()).thenReturn(user(3L, UserRole.EMPLOYEE));

        assertThrows(NotFoundException.class, () -> service.getTicketDetails(1L));
    }

    @Test
    void employeeCanReadOwnTicketDetails() {
        User author = user(1L, UserRole.EMPLOYEE);
        Ticket ticket = ticket(TicketStatus.NEW, author, null);
        when(repository.findById(1L)).thenReturn(Optional.of(ticket));
        when(currentUser.get()).thenReturn(author);
        when(messageService.getMessagesForTicket(1L)).thenReturn(List.of());
        when(extensionRepository.findAllByTicketIdOrderByCreatedAtAsc(1L)).thenReturn(List.of());

        var response = service.getTicketDetails(1L);

        assertEquals(1L, response.id());
    }

    @Test
    void agentSeesOwnAndNewTickets() {
        User agent = user(2L, UserRole.AGENT);
        Ticket own = ticket(TicketStatus.IN_PROGRESS, user(1L, UserRole.EMPLOYEE), agent);
        Ticket unassigned = ticket(TicketStatus.NEW, user(1L, UserRole.EMPLOYEE), null);
        when(currentUser.get()).thenReturn(agent);
        when(repository.findAllByAssigneeIdOrStatusOrderByCreatedAtDesc(2L, TicketStatus.NEW))
                .thenReturn(List.of(own, unassigned));

        var tickets = service.getAllTickets(null);

        assertEquals(2, tickets.size());
        verify(repository).findAllByAssigneeIdOrStatusOrderByCreatedAtDesc(2L, TicketStatus.NEW);
        verify(repository, never()).findAllByOrderByCreatedAtDesc();
    }

    @Test
    void agentSeesOnlyNewTicketsWhenFilteringByNew() {
        User agent = user(2L, UserRole.AGENT);
        Ticket unassigned = ticket(TicketStatus.NEW, user(1L, UserRole.EMPLOYEE), null);
        when(currentUser.get()).thenReturn(agent);
        when(repository.findAllByStatusOrderByCreatedAtDesc(TicketStatus.NEW))
                .thenReturn(List.of(unassigned));

        var tickets = service.getAllTickets(TicketStatus.NEW);

        assertEquals(1, tickets.size());
        verify(repository).findAllByStatusOrderByCreatedAtDesc(TicketStatus.NEW);
        verify(repository, never()).findAllByOrderByCreatedAtDesc();
    }

    @Test
    void managerSeesAllTickets() {
        User manager = user(3L, UserRole.MANAGER);
        Ticket ticket = ticket(TicketStatus.NEW, user(1L, UserRole.EMPLOYEE), null);
        when(currentUser.get()).thenReturn(manager);
        when(repository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(ticket));

        var tickets = service.getAllTickets(null);

        assertEquals(1, tickets.size());
        verify(repository).findAllByOrderByCreatedAtDesc();
    }

    @Test
    void ticketsAreOrderedByStatusThenId() {
        User manager = user(3L, UserRole.MANAGER);
        User creator = user(1L, UserRole.EMPLOYEE);
        List<Ticket> unsorted = List.of(
                ticket(10L, TicketStatus.CLOSED, creator, null),
                ticket(8L, TicketStatus.RESOLVED, creator, null),
                ticket(6L, TicketStatus.ANSWERED, creator, null),
                ticket(4L, TicketStatus.WAITING_USER, creator, null),
                ticket(5L, TicketStatus.IN_PROGRESS, creator, null),
                ticket(3L, TicketStatus.NEW, creator, null),
                ticket(1L, TicketStatus.NEW, creator, null)
        );
        when(currentUser.get()).thenReturn(manager);
        when(repository.findAllByOrderByCreatedAtDesc()).thenReturn(unsorted);

        var tickets = service.getAllTickets(null);

        assertEquals(List.of(1L, 3L, 5L, 4L, 6L, 8L, 10L),
                tickets.stream().map(response -> response.id()).toList());
    }

    private Ticket ticket(TicketStatus status, User creator, User assignee) {
        return ticket(1L, status, creator, assignee);
    }

    private Ticket ticket(Long id, TicketStatus status, User creator, User assignee) {
        Ticket ticket = new Ticket();
        setId(ticket, id);
        ticket.setTitle("Не работает почта");
        ticket.setDescription("Описание проблемы");
        ticket.setStatus(status);
        ticket.setCreatedAt(LocalDateTime.now());
        ticket.setCreator(creator);
        ticket.setAssignee(assignee);
        ticket.setCategory(category());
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

    private Category category() {
        Category category = new Category();
        setId(category, 1L);
        category.setName("Оборудование");
        return category;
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
