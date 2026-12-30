package com.medilink.eventvolunteer;

import com.medilink.eventvolunteer.config.RabbitConfig;
import com.medilink.eventvolunteer.enums.EventStatus;
import com.medilink.eventvolunteer.messaging.consumer.DemoEventConsumer;
import com.medilink.eventvolunteer.repository.HealthEventRepository;
import com.medilink.eventvolunteer.service.HealthEventService;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.config.import=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "medilink.outbox.poll-ms=200",
        "spring.cloud.openfeign.client.config.user-service.read-timeout=800"
})
@AutoConfigureMockMvc
@ActiveProfiles("messaging-demo")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class EventVolunteerServiceApplicationTests {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");
    @Container
    static final RabbitMQContainer RABBIT = new RabbitMQContainer("rabbitmq:4.2-management");
    static HttpServer users;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry properties) throws IOException {
        users = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        users.createContext("/internal/users/", exchange -> {
            try (exchange) {
                String id = exchange.getRequestURI().getPath().replace("/internal/users/", "");
                if ("999".equals(id)) {
                    try {
                        Thread.sleep(1500);
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                    }
                }
                int status = switch (id) {
                    case "404" -> 404;
                    case "503" -> 503;
                    case "403" -> 403;
                    default -> 200;
                };
                String body = switch (id) {
                    case "502" -> "{";
                    case "410" -> "{\"id\":410,\"status\":\"SUSPENDED\"}";
                    case "411" -> "{\"id\":411,\"status\":\"UNKNOWN\"}";
                    case "501" -> "{\"id\":501}";
                    case "500" -> "{\"id\":123,\"status\":\"ACTIVE\"}";
                    default -> "{\"id\":" + id + ",\"status\":\"" + (id.equals("409") ? "INACTIVE" : "ACTIVE") + "\"}";
                };
                byte[] payload = body.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, payload.length);
                exchange.getResponseBody().write(payload);
            }
        });
        users.createContext("/internal/users/me", exchange -> {
            try (exchange) {
                String bearer = exchange.getRequestHeaders().getFirst("Authorization");
                String identity = switch (bearer == null ? "" : bearer) {
                    case "Bearer token" -> "{\"id\":1001,\"keycloakId\":\"admin-test\",\"role\":\"ADMIN\",\"status\":\"ACTIVE\"}";
                    case "Bearer patient-token" -> "{\"id\":1002,\"keycloakId\":\"patient-token\",\"role\":\"PATIENT\",\"status\":\"ACTIVE\"}";
                    case "Bearer other-patient" -> "{\"id\":1003,\"keycloakId\":\"other-patient\",\"role\":\"PATIENT\",\"status\":\"ACTIVE\"}";
                    case "Bearer volunteer-token" -> "{\"id\":1004,\"keycloakId\":\"volunteer-token\",\"role\":\"VOLUNTEER\",\"status\":\"ACTIVE\"}";
                    case "Bearer other-volunteer" -> "{\"id\":1005,\"keycloakId\":\"other-volunteer\",\"role\":\"VOLUNTEER\",\"status\":\"ACTIVE\"}";
                    case "Bearer suspended" -> "{\"id\":1006,\"keycloakId\":\"suspended\",\"role\":\"PATIENT\",\"status\":\"SUSPENDED\"}";
                    default -> null;
                };
                if (identity == null) {
                    exchange.sendResponseHeaders(401, -1);
                    return;
                }
                byte[] payload = identity.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, payload.length);
                exchange.getResponseBody().write(payload);
            }
        });
        users.start();
        properties.add("spring.cloud.discovery.client.simple.instances.user-service[0].uri",
                () -> "http://127.0.0.1:" + users.getAddress().getPort());
        properties.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        properties.add("spring.datasource.username", POSTGRES::getUsername);
        properties.add("spring.datasource.password", POSTGRES::getPassword);
        properties.add("spring.rabbitmq.host", RABBIT::getHost);
        properties.add("spring.rabbitmq.port", RABBIT::getAmqpPort);
        properties.add("spring.rabbitmq.username", RABBIT::getAdminUsername);
        properties.add("spring.rabbitmq.password", RABBIT::getAdminPassword);
    }

    @AfterAll
    static void stopMock() {
        if (users != null) {
            users.stop(0);
        }
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired RabbitTemplate rabbit;
    @Autowired HealthEventService events;
    @Autowired HealthEventRepository eventRepository;
    @Autowired PlatformTransactionManager transactions;
    @MockitoSpyBean DemoEventConsumer consumer;

    private final LocalDateTime start = LocalDateTime.now().plusDays(7).truncatedTo(ChronoUnit.SECONDS);

    @Test
    void documentsAllOperationsAndServesSwagger() throws Exception {
        var spec = call(get("/v3/api-docs"), 200);
        assertThat(spec.path("info").path("title").asString()).isEqualTo("MediLink - Event & Volunteer API");
        assertThat(spec.path("info").path("version").asString()).isEqualTo("1.0.0");
        int count = 0;
        for (JsonNode path : spec.path("paths")) {
            for (JsonNode operation : path) {
                assertThat(operation.path("summary").asString()).isNotBlank();
                assertThat(operation.path("responses").path("500").path("content")
                        .path("application/json").path("schema").path("$ref").asString()).endsWith("/ApiError");
                count++;
            }
        }
        assertThat(count).isEqualTo(22);
        mvc.perform(get("/swagger-ui/index.html")).andExpect(result ->
                assertThat(result.getResponse().getStatus()).isEqualTo(200));
        for (String resource : List.of("events", "registrations", "missions", "applications")) {
            assertThat(call(get("/api/" + resource), 200).isArray()).isTrue();
        }
    }

    @Test
    void validatesFeignResponsesAndFailsClosed() throws Exception {
        for (var check : List.of(
                new UserCheck(404, 404, "USER_NOT_FOUND"),
                new UserCheck(409, 409, "USER_INACTIVE"),
                new UserCheck(410, 409, "USER_INACTIVE"),
                new UserCheck(411, 502, "USER_SERVICE_INVALID_RESPONSE"),
                new UserCheck(403, 502, "USER_SERVICE_INVALID_RESPONSE"),
                new UserCheck(500, 502, "USER_SERVICE_INVALID_RESPONSE"),
                new UserCheck(501, 502, "USER_SERVICE_INVALID_RESPONSE"),
                new UserCheck(502, 502, "USER_SERVICE_INVALID_RESPONSE"),
                new UserCheck(503, 503, "USER_SERVICE_UNAVAILABLE"),
                new UserCheck(999, 504, "USER_SERVICE_TIMEOUT"))) {
            long before = jdbc.queryForObject("SELECT count(*) FROM health_events", Long.class);
            assertThat(call(post("/api/events").contentType("application/json")
                    .content(eventBody(1, check.id())), check.status()).path("code").asString())
                    .isEqualTo(check.code());
            assertThat(jdbc.queryForObject("SELECT count(*) FROM health_events", Long.class)).isEqualTo(before);
        }
        long event = published(1);
        long mission = createMission(event, 1);
        for (String resource : List.of("registrations", "applications")) {
            var body = Map.of(resource.equals("registrations") ? "eventId" : "missionId",
                    resource.equals("registrations") ? event : mission, "userId", 404);
            assertThat(call(post("/api/" + resource).contentType("application/json")
                    .content(json.writeValueAsString(body)), 404).path("code").asString()).isEqualTo("USER_NOT_FOUND");
        }
    }

    private record UserCheck(int id, int status, String code) {}

    @Test
    void serializesDuplicateSubmissionsForTheSameUser() throws Exception {
        long event = published(2);
        long mission = createMission(event, 2);
        String registration = json.writeValueAsString(Map.of("eventId", event, "userId", 1001));
        String application = json.writeValueAsString(Map.of("missionId", mission, "userId", 1001));
        assertThat(race(() -> status(post("/api/registrations").contentType("application/json").content(registration)),
                () -> status(post("/api/registrations").contentType("application/json").content(registration))))
                .containsExactlyInAnyOrder(201, 409);
        assertThat(race(() -> status(post("/api/applications").contentType("application/json").content(application)),
                () -> status(post("/api/applications").contentType("application/json").content(application))))
                .containsExactlyInAnyOrder(201, 409);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM event_registrations WHERE event_id=?", Long.class, event)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM volunteer_applications WHERE mission_id=?", Long.class, mission)).isEqualTo(1);
    }

    @Test
    void serializesTheLastRegistrationAndVolunteerPlaces() throws Exception {
        long event = published(1);
        long mission = createMission(event, 1);
        long first = enroll("registrations", "eventId", event, 1001);
        long second = enroll("registrations", "eventId", event, 1002);
        assertThat(race(() -> status(patch("/api/registrations/{id}/confirm", first)),
                () -> status(patch("/api/registrations/{id}/confirm", second))))
                .containsExactlyInAnyOrder(200, 409);

        long volunteerOne = enroll("applications", "missionId", mission, 1001);
        long volunteerTwo = enroll("applications", "missionId", mission, 1002);
        assertThat(race(() -> status(patch("/api/applications/{id}/accept", volunteerOne)),
                () -> status(patch("/api/applications/{id}/accept", volunteerTwo))))
                .containsExactlyInAnyOrder(200, 409);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM event_registrations WHERE event_id=? AND status='CONFIRMED'",
                Long.class, event)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM volunteer_applications WHERE mission_id=? AND status='ACCEPTED'",
                Long.class, mission)).isEqualTo(1);
    }

    @Test
    void serializesCapacityReductionsAgainstNewConfirmationsAndAcceptances() throws Exception {
        long event = published(2);
        long first = enroll("registrations", "eventId", event, 1001);
        long second = enroll("registrations", "eventId", event, 1002);
        call(patch("/api/registrations/{id}/confirm", first), 200);
        assertThat(race(() -> status(patch("/api/registrations/{id}/confirm", second)),
                () -> status(put("/api/events/{id}", event).contentType("application/json").content(eventBody(1, 1001)))))
                .containsExactlyInAnyOrder(200, 409);

        long mission = createMission(event, 2);
        long volunteerOne = enroll("applications", "missionId", mission, 1001);
        long volunteerTwo = enroll("applications", "missionId", mission, 1002);
        call(patch("/api/applications/{id}/accept", volunteerOne), 200);
        assertThat(race(() -> status(patch("/api/applications/{id}/accept", volunteerTwo)),
                () -> status(put("/api/missions/{id}", mission).contentType("application/json").content(missionBody(event, 1)))))
                .containsExactlyInAnyOrder(200, 409);
    }

    @Test
    void waitingWritesObserveTheCancellationOnceTheParentLockIsReleased() throws Exception {
        long event = published(2);
        long mission = createMission(event, 2);
        long application = enroll("applications", "missionId", mission, 1001);
        long registration = enroll("registrations", "eventId", event, 1001);
        var executor = Executors.newFixedThreadPool(3);
        var cancel = new CountDownLatch(1);
        try {
            var locked = new CountDownLatch(1);
            var cancellation = executor.submit(() -> new TransactionTemplate(transactions).execute(tx -> {
                eventRepository.findByIdForUpdate(event).orElseThrow();
                locked.countDown();
                try {
                    assertThat(cancel.await(25, TimeUnit.SECONDS)).isTrue();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(ex);
                }
                events.changeStatus(event, EventStatus.CANCELLED);
                return null;
            }));
            assertThat(locked.await(5, TimeUnit.SECONDS)).isTrue();
            var acceptance = executor.submit(() -> status(patch("/api/applications/{id}/accept", application)));
            var confirmation = executor.submit(() -> status(patch("/api/registrations/{id}/confirm", registration)));
            eventually(() -> jdbc.queryForObject("""
                    SELECT count(*) FROM pg_stat_activity
                    WHERE wait_event_type='Lock' AND query ILIKE '%health_events%for%'
                    """, Long.class) >= 2);
            cancel.countDown();
            cancellation.get(5, TimeUnit.SECONDS);
            assertThat(acceptance.get(5, TimeUnit.SECONDS)).isEqualTo(400);
            assertThat(confirmation.get(5, TimeUnit.SECONDS)).isEqualTo(400);
            assertThat(call(get("/api/applications/{id}", application), 200).path("status").asString()).isEqualTo("PENDING");
            assertThat(call(get("/api/registrations/{id}", registration), 200).path("status").asString()).isEqualTo("PENDING");
        } finally {
            cancel.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void emitsAllSevenTransitionsAndIgnoresDuplicates() throws Exception {
        long event = published(1);
        long mission = createMission(event, 1);
        long registration = enroll("registrations", "eventId", event, 1001);
        long accepted = enroll("applications", "missionId", mission, 1001);
        long rejected = enroll("applications", "missionId", mission, 1002);
        call(patch("/api/registrations/{id}/confirm", registration), 200);
        call(patch("/api/registrations/{id}/cancel", registration), 200);
        call(patch("/api/applications/{id}/accept", accepted), 200);
        call(patch("/api/applications/{id}/reject", rejected), 200);
        call(patch("/api/applications/{id}/cancel", accepted), 200);
        call(patch("/api/events/{id}/status", event).param("status", "CANCELLED"), 200);
        eventually(() -> jdbc.queryForObject("""
                SELECT count(*) FROM event_outbox o JOIN event_demo_inbox i ON i.id=o.id
                WHERE (o.payload::jsonb ->> 'healthEventId')::bigint=? AND o.published_at IS NOT NULL
                """, Long.class, event) == 7);
        assertThat(jdbc.queryForList("""
                SELECT payload::jsonb ->> 'eventType' FROM event_outbox
                WHERE (payload::jsonb ->> 'healthEventId')::bigint=?
                """, String.class, event)).containsExactlyInAnyOrder("HealthEventPublished", "HealthEventCancelled",
                "EventRegistrationConfirmed", "EventRegistrationCancelled", "VolunteerApplicationAccepted",
                "VolunteerApplicationRejected", "VolunteerApplicationCancelled");

        UUID id = outboxId(event);
        String payload = jdbc.queryForObject("SELECT payload FROM event_outbox WHERE id=?", String.class, id);
        JsonNode envelope = json.readTree(payload);
        assertThat(envelope.path("eventId").asString()).isEqualTo(id.toString());
        assertThat(envelope.path("eventType").asString()).isEqualTo("HealthEventPublished");
        assertThat(envelope.path("schemaVersion").asInt()).isEqualTo(1);
        assertThat(envelope.path("healthEventId").asLong()).isEqualTo(event);
        assertThat(envelope.path("occurredAt").isString()).isTrue();
        assertThat(envelope.path("healthEvent").path("type").asString()).isEqualTo("AWARENESS");
        send(payload, id);
        verify(consumer, timeout(5000).times(2))
                .receive(argThat(delivery -> id.toString().equals(delivery.getMessageProperties().getMessageId())));
        assertThat(received(id)).isEqualTo(1);
    }

    @Test
    void rollsBackTheOutboxWithTheBusinessTransaction() throws Exception {
        long event = createEvent(1);
        UUID rolledBack = new TransactionTemplate(transactions).execute(tx -> {
            events.changeStatus(event, EventStatus.PUBLISHED);
            UUID id = outboxId(event);
            tx.setRollbackOnly();
            return id;
        });
        assertThat(rolledBack).isNotNull();
        assertThat(call(get("/api/events/{id}", event), 200).path("status").asString()).isEqualTo("DRAFT");
        assertThat(outboxId(event)).isNull();
        assertThat(received(rolledBack)).isZero();
    }

    @Test
    void retainsAndRetriesAnOutboxRowAcrossABrokerOutage() throws Exception {
        long event = createEvent(1);
        UUID id;
        try {
            assertThat(RABBIT.execInContainer("rabbitmqctl", "stop_app").getExitCode()).isZero();
            call(patch("/api/events/{id}/status", event).param("status", "PUBLISHED"), 200);
            id = outboxId(event);
            eventually(() -> jdbc.queryForObject("SELECT attempts FROM event_outbox WHERE id=?", Integer.class, id) > 0);
            assertThat(publishedAt(id)).isFalse();
            assertThat(received(id)).isZero();
        } finally {
            assertThat(RABBIT.execInContainer("rabbitmqctl", "start_app").getExitCode()).isZero();
        }
        eventually(() -> received(id) == 1 && publishedAt(id));
    }

    @Test
    void retriesPoisonMessagesThenRoutesThemToTheDeadLetterQueue() {
        UUID id = UUID.randomUUID();
        send("{malformed", id);
        var dead = rabbit.receive(RabbitConfig.DEMO_DLQ, 10000);
        assertThat(dead).isNotNull();
        assertThat(dead.getMessageProperties().getMessageId()).isEqualTo(id.toString());
        assertThat(dead.getMessageProperties().getHeaders()).containsKey("x-death");
        verify(consumer, times(3))
                .receive(argThat(delivery -> id.toString().equals(delivery.getMessageProperties().getMessageId())));
        assertThat(received(id)).isZero();
    }

    @Test
    void securityRejectsAnonymousAndInsufficientRole() throws Exception {
        assertThat(mvc.perform(get("/api/events")).andReturn().getResponse().getStatus()).isEqualTo(401);
        assertThat(asUser(post("/api/events").contentType("application/json").content(eventBody(2, 1002)),
                "patient-token", "PATIENT")).isEqualTo(403);
        assertThat(asUser(get("/api/events"), "suspended", "PATIENT")).isEqualTo(403);
        long draft = createEvent(2);
        assertThat(asUser(get("/api/events/{id}", draft), "patient-token", "PATIENT")).isEqualTo(403);
    }

    @Test
    void patientAndVolunteerOwnership() throws Exception {
        long event = published(8);
        long registration = enroll("registrations", "eventId", event, 1002);
        assertThat(asUser(get("/api/registrations/{id}", registration), "patient-token", "PATIENT")).isEqualTo(200);
        assertThat(asUser(get("/api/registrations/{id}", registration), "other-patient", "PATIENT")).isEqualTo(403);
        assertThat(asUser(patch("/api/registrations/{id}/cancel", registration), "other-patient", "PATIENT")).isEqualTo(403);
        assertThat(asUser(patch("/api/registrations/{id}/cancel", registration), "patient-token", "PATIENT")).isEqualTo(200);
        long mission = createMission(event, 3);
        long application = enroll("applications", "missionId", mission, 1004);
        assertThat(asUser(get("/api/applications/{id}", application), "volunteer-token", "VOLUNTEER")).isEqualTo(200);
        assertThat(asUser(get("/api/applications/{id}", application), "other-volunteer", "VOLUNTEER")).isEqualTo(403);
        assertThat(asUser(patch("/api/applications/{id}/cancel", application), "other-volunteer", "VOLUNTEER")).isEqualTo(403);
        assertThat(asUser(patch("/api/applications/{id}/cancel", application), "volunteer-token", "VOLUNTEER")).isEqualTo(200);
    }

    private int asUser(MockHttpServletRequestBuilder request, String token, String role) throws Exception {
        return mvc.perform(request.with(jwt().jwt(j -> j.subject(token).tokenValue(token))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role)))).andReturn().getResponse().getStatus();
    }

    private JsonNode call(RequestBuilder request, int expected) throws Exception {
        var response = mvc.perform(((MockHttpServletRequestBuilder) request).with(jwt().jwt(j -> j.subject("admin-test")).authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))).andReturn().getResponse();
        String body = response.getContentAsString(StandardCharsets.UTF_8);
        assertThat(response.getStatus()).as(body).isEqualTo(expected);
        return body.isEmpty() ? null : json.readTree(body);
    }

    private int status(RequestBuilder request) throws Exception {
        return mvc.perform(((MockHttpServletRequestBuilder) request).with(jwt().jwt(j -> j.subject("admin-test")).authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))).andReturn().getResponse().getStatus();
    }

    private long createEvent(int capacity) throws Exception {
        return call(post("/api/events").contentType("application/json").content(eventBody(capacity, 1001)), 201)
                .path("id").asLong();
    }

    private long published(int capacity) throws Exception {
        long event = createEvent(capacity);
        call(patch("/api/events/{id}/status", event).param("status", "PUBLISHED"), 200);
        return event;
    }

    private long createMission(long event, int places) throws Exception {
        return call(post("/api/missions").contentType("application/json").content(missionBody(event, places)), 201)
                .path("id").asLong();
    }

    private long enroll(String resource, String parent, long id, int user) throws Exception {
        return call(post("/api/" + resource).contentType("application/json")
                .content(json.writeValueAsString(Map.of(parent, id, "userId", user))), 201).path("id").asLong();
    }

    private String eventBody(int capacity, int organizer) {
        return json.writeValueAsString(Map.of("title", "Démonstration fictive", "city", "Tunis",
                "type", "AWARENESS", "startDate", start, "endDate", start.plusHours(4),
                "capacity", capacity, "organizerId", organizer));
    }

    private String missionBody(long event, int places) {
        return json.writeValueAsString(Map.of("eventId", event, "title", "Accueil fictif",
                "requiredVolunteers", places, "startTime", start.plusHours(1), "endTime", start.plusHours(2)));
    }

    private UUID outboxId(long event) {
        return jdbc.query("""
                SELECT id FROM event_outbox WHERE (payload::jsonb ->> 'healthEventId')::bigint=?
                AND payload::jsonb ->> 'eventType' = 'HealthEventPublished'
                """, (row, index) -> row.getObject(1, UUID.class), event).stream().findFirst().orElse(null);
    }

    private long received(UUID id) {
        return jdbc.queryForObject("SELECT count(*) FROM event_demo_inbox WHERE id=?", Long.class, id);
    }

    private boolean publishedAt(UUID id) {
        return jdbc.queryForObject("SELECT published_at IS NOT NULL FROM event_outbox WHERE id=?", Boolean.class, id);
    }

    private void send(String payload, UUID id) {
        rabbit.send("", RabbitConfig.DEMO_QUEUE, MessageBuilder.withBody(payload.getBytes(StandardCharsets.UTF_8))
                .setContentType("application/json").setMessageId(id.toString()).build());
    }

    private List<Integer> race(Callable<Integer> first, Callable<Integer> second) throws Exception {
        var barrier = new CyclicBarrier(2);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var left = executor.submit(() -> {
                barrier.await(5, TimeUnit.SECONDS);
                return first.call();
            });
            var right = executor.submit(() -> {
                barrier.await(5, TimeUnit.SECONDS);
                return second.call();
            });
            return List.of(left.get(10, TimeUnit.SECONDS), right.get(10, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
        }
    }

    private static void eventually(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (!condition.getAsBoolean()) {
            assertThat(System.nanoTime()).as("condition observée avant l’expiration").isLessThan(deadline);
            Thread.sleep(100);
        }
    }
}
