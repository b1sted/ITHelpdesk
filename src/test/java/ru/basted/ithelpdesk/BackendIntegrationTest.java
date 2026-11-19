package ru.basted.ithelpdesk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import ru.basted.ithelpdesk.category.repository.CategoryRepository;
import ru.basted.ithelpdesk.department.entity.Department;
import ru.basted.ithelpdesk.department.repository.DepartmentRepository;
import ru.basted.ithelpdesk.settings.entity.SupportSettings;
import ru.basted.ithelpdesk.settings.repository.SupportSettingsRepository;
import ru.basted.ithelpdesk.ticket.service.TicketAutoCloseService;
import ru.basted.ithelpdesk.user.entity.User;
import ru.basted.ithelpdesk.user.entity.UserRole;
import ru.basted.ithelpdesk.user.repository.UserRepository;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = {
        "app.security.strict-secrets=false",
        "app.seed.admin-password=Admin2024!",
        "app.ticket.auto-close-check-ms=3600000",
        "app.ticket.overdue-hours=24"
})
@AutoConfigureMockMvc
@Testcontainers
class BackendIntegrationTest {
    private static final String PASSWORD = "Password123!";
    private static final String ADMIN_EMAIL = "admin@company.ru";
    private static final String ADMIN_PASSWORD = "Admin2024!";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("postgres:16-alpine")
    );

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private DepartmentRepository departmentRepository;
    @Autowired
    private CategoryRepository categoryRepository;
    @Autowired
    private SupportSettingsRepository settingsRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private TicketAutoCloseService autoCloseService;

    private Department department;
    private Long categoryId;

    @BeforeEach
    void setUp() {
        department = departmentRepository.findAllByOrderByIdAsc().getFirst();
        categoryId = categoryRepository.findAllByOrderByIdAsc().getFirst().getId();
    }

    @Test
    void employeeCannotReadUserDirectoryAndHealthIsPublic() throws Exception {
        User employee = createUser("employee", UserRole.EMPLOYEE, 10, 24);
        String token = login(employee.getEmail(), PASSWORD);

        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/api/v1/users").header("Authorization", bearer(token)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Ресурс не найден"));

        mockMvc.perform(get("/api/v1/tickets").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20));
    }

    @Test
    void ticketListIsPaginatedScopedAndSortedByStatus() throws Exception {
        User employee = createUser("list-employee", UserRole.EMPLOYEE, 10, 24);
        User agent = createUser("list-agent", UserRole.AGENT, 10, 24);
        String employeeToken = login(employee.getEmail(), PASSWORD);
        String agentToken = login(agent.getEmail(), PASSWORD);

        long first = createTicket(employeeToken, "Первая");
        long second = createTicket(employeeToken, "Вторая");
        long third = createTicket(employeeToken, "Третья");
        claim(agentToken, third);

        mockMvc.perform(get("/api/v1/tickets?page=0&size=2")
                        .header("Authorization", bearer(employeeToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].id").value((int) first))
                .andExpect(jsonPath("$.content[1].id").value((int) second));

        mockMvc.perform(get("/api/v1/tickets?page=1&size=2")
                        .header("Authorization", bearer(employeeToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value((int) third))
                .andExpect(jsonPath("$.content[0].status").value("IN_PROGRESS"));

        mockMvc.perform(get("/api/v1/tickets?scope=ARCHIVE")
                        .header("Authorization", bearer(employeeToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(get("/api/v1/tickets?status=IN_PROGRESS")
                        .header("Authorization", bearer(agentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value((int) third));
    }

    @Test
    void resolvedTicketIsReadOnlyAndReopenHistoryIsStored() throws Exception {
        User employee = createUser("reopen-employee", UserRole.EMPLOYEE, 10, 24);
        User agent = createUser("reopen-agent", UserRole.AGENT, 10, 24);
        String employeeToken = login(employee.getEmail(), PASSWORD);
        String agentToken = login(agent.getEmail(), PASSWORD);

        long ticketId = createTicket(employeeToken, "Возврат");
        claim(agentToken, ticketId);
        changeStatus(agentToken, ticketId, "RESOLVED", null);

        mockMvc.perform(post("/api/v1/tickets/" + ticketId + "/messages")
                        .header("Authorization", bearer(employeeToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("text", "Ещё вопрос"))))
                .andExpect(status().isConflict());

        changeStatus(employeeToken, ticketId, "IN_PROGRESS", "Проблема вернулась");

        mockMvc.perform(get("/api/v1/tickets/" + ticketId)
                        .header("Authorization", bearer(employeeToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.reopenings.length()").value(1))
                .andExpect(jsonPath("$.reopenings[0].reason").value("Проблема вернулась"))
                .andExpect(jsonPath("$.reopenings[0].reopenedBy.id")
                        .value(employee.getId().intValue()));
    }

    @Test
    void databaseRejectsSecondPendingRequest() throws Exception {
        User employee = createUser("request-employee", UserRole.EMPLOYEE, 10, 24);
        User agent = createUser("request-agent", UserRole.AGENT, 10, 24);
        String employeeToken = login(employee.getEmail(), PASSWORD);
        String agentToken = login(agent.getEmail(), PASSWORD);

        long ticketId = createTicket(employeeToken, "Запрос");
        claim(agentToken, ticketId);

        mockMvc.perform(post("/api/v1/tickets/" + ticketId + "/requests")
                        .header("Authorization", bearer(agentToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("type", "RELEASE", "reason", "Нужна помощь"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"));

        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update("""
                INSERT INTO ticket_requests
                    (type, status, reason, created_at, ticket_id, requester_id, version)
                VALUES ('RELEASE', 'PENDING', 'дубль', now(), ?, ?, 0)
                """, ticketId, agent.getId()));
    }

    @Test
    void autoCloseClosesBackdatedResolvedTicket() throws Exception {
        User employee = createUser("close-employee", UserRole.EMPLOYEE, 10, 24);
        User agent = createUser("close-agent", UserRole.AGENT, 10, 24);
        String employeeToken = login(employee.getEmail(), PASSWORD);
        String agentToken = login(agent.getEmail(), PASSWORD);
        String adminToken = login(ADMIN_EMAIL, ADMIN_PASSWORD);

        long ticketId = createTicket(employeeToken, "Автозакрытие");
        claim(agentToken, ticketId);
        changeStatus(agentToken, ticketId, "RESOLVED", null);
        jdbcTemplate.update(
                "UPDATE tickets SET resolved_at = ? WHERE id = ?",
                OffsetDateTime.now(ZoneOffset.UTC).minusHours(2),
                ticketId
        );
        SupportSettings settings = settingsRepository.findFirstByOrderByIdAsc().orElseThrow();
        settings.setAutoCloseResolvedHours(1);
        settingsRepository.saveAndFlush(settings);

        autoCloseService.closeResolvedTickets();

        mockMvc.perform(get("/api/v1/tickets/" + ticketId)
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"))
                .andExpect(jsonPath("$.closedAt").isNotEmpty());
        settings.setAutoCloseResolvedHours(0);
        settingsRepository.saveAndFlush(settings);
    }

    @Test
    void releasedOverdueTicketIsProlongedForClaimingAgent() throws Exception {
        User employee = createUser("sla-employee", UserRole.EMPLOYEE, 10, 24);
        User firstAgent = createUser("sla-agent-1", UserRole.AGENT, 10, 24);
        User secondAgent = createUser("sla-agent-2", UserRole.AGENT, 10, 8);
        User manager = createUser("sla-manager", UserRole.MANAGER, 10, 24);
        String employeeToken = login(employee.getEmail(), PASSWORD);
        String firstAgentToken = login(firstAgent.getEmail(), PASSWORD);
        String secondAgentToken = login(secondAgent.getEmail(), PASSWORD);
        String managerToken = login(manager.getEmail(), PASSWORD);

        long ticketId = createTicket(employeeToken, "Просроченная");
        claim(firstAgentToken, ticketId);
        long requestId = createRequest(firstAgentToken, ticketId);
        decide(managerToken, requestId);
        jdbcTemplate.update(
                "UPDATE tickets SET created_at = ? WHERE id = ?",
                OffsetDateTime.now(ZoneOffset.UTC).minusHours(10),
                ticketId
        );

        MvcResult result = mockMvc.perform(patch("/api/v1/tickets/" + ticketId + "/assign")
                        .header("Authorization", bearer(secondAgentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overdue").value(false))
                .andReturn();

        JsonNode claim = objectMapper.readTree(result.getResponse().getContentAsString());
        assertTrue(claim.get("extensionHours").asInt() >= 10);

        mockMvc.perform(get("/api/v1/tickets/" + ticketId)
                        .header("Authorization", bearer(employeeToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deadlineExtensions[0].reason")
                        .value("Автоматическое продление срока после отказа предыдущего специалиста"));
    }

    @Test
    void concurrentClaimsCannotExceedAgentLimit() throws Exception {
        User employee = createUser("race-employee", UserRole.EMPLOYEE, 10, 24);
        User agent = createUser("race-agent", UserRole.AGENT, 1, 24);
        String employeeToken = login(employee.getEmail(), PASSWORD);
        String agentToken = login(agent.getEmail(), PASSWORD);

        long first = createTicket(employeeToken, "Гонка 1");
        long second = createTicket(employeeToken, "Гонка 2");

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Integer> firstClaim = executor.submit(
                    () -> claimConcurrently(agentToken, first, ready, start)
            );
            Future<Integer> secondClaim = executor.submit(
                    () -> claimConcurrently(agentToken, second, ready, start)
            );
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();

            List<Integer> statuses = List.of(
                    firstClaim.get(20, TimeUnit.SECONDS),
                    secondClaim.get(20, TimeUnit.SECONDS)
            );
            assertEquals(1, statuses.stream().filter(code -> code == 200).count());
            assertEquals(1, statuses.stream().filter(code -> code == 409).count());
        } finally {
            executor.shutdownNow();
        }

        mockMvc.perform(get("/api/v1/tickets?status=IN_PROGRESS")
                        .header("Authorization", bearer(agentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    private int claimConcurrently(
            String token,
            long ticketId,
            CountDownLatch ready,
            CountDownLatch start
    ) throws Exception {
        ready.countDown();
        start.await(10, TimeUnit.SECONDS);
        return mockMvc.perform(patch("/api/v1/tickets/" + ticketId + "/assign")
                        .header("Authorization", bearer(token)))
                .andReturn()
                .getResponse()
                .getStatus();
    }

    private User createUser(String prefix, UserRole role, int ticketLimit, int timeLimitHours) {
        User user = new User();
        user.setFullName("Тестовый " + prefix);
        user.setEmail(prefix + "-" + UUID.randomUUID() + "@company.ru");
        user.setPassword(passwordEncoder.encode(PASSWORD));
        user.setRole(role);
        user.setTicketLimit(ticketLimit);
        user.setTimeLimitHours(timeLimitHours);
        user.setDepartment(department);
        return userRepository.saveAndFlush(user);
    }

    private String login(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("token")
                .stringValue();
    }

    private long createTicket(String token, String title) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/tickets")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "title", title,
                                "description", "Описание проблемы",
                                "categoryId", categoryId
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private void claim(String token, long ticketId) throws Exception {
        mockMvc.perform(patch("/api/v1/tickets/" + ticketId + "/assign")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk());
    }

    private void changeStatus(String token, long ticketId, String status, String reason)
            throws Exception {
        Map<String, Object> body = reason == null
                ? Map.of("status", status)
                : Map.of("status", status, "reason", reason);
        mockMvc.perform(patch("/api/v1/tickets/" + ticketId + "/status")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andExpect(status().isOk());
    }

    private long createRequest(String token, long ticketId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/tickets/" + ticketId + "/requests")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("type", "RELEASE", "reason", "Нужна помощь"))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private void decide(String token, long requestId) throws Exception {
        mockMvc.perform(patch("/api/v1/requests/" + requestId + "/decision")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "APPROVED", "comment", "Согласовано"))))
                .andExpect(status().isOk());
    }

    private String json(Object value) {
        return objectMapper.writeValueAsString(value);
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
