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
        "EVENT_AI_ENABLED=false",
        "EVENT_GROQ_API_KEY=",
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
                    case "Bearer suspended-volunteer" -> "{\"id\":1007,\"keycloakId\":\"suspended-volunteer\",\"role\":\"VOLUNTEER\",\"status\":\"SUSPENDED\"}";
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
        assertThat(count).isEqualTo(37);
        mvc.perform(get("/swagger-ui/index.html")).andExpect(result ->
                assertThat(result.getResponse().getStatus()).isEqualTo(200));
        for (String resource : List.of("events", "registrations", "missions", "applications")) {
            assertThat(call(get("/api/" + resource), 200).isArray()).isTrue();
        }
    }

    @Test
    void advancedSearchPaginationVisibilityAndExport() throws Exception {
        long first = createEvent(9);
        long second = createEvent(12);
        jdbc.update("update health_events set title=?,city=?,status='PUBLISHED' where id=?", "École avancée alpha", "Tunis", first);
        jdbc.update("update health_events set title=?,city=? where id=?", "École avancée beta", "Tunis", second);
        long outboxBefore = jdbc.queryForObject("select count(*) from event_outbox", Long.class);
        var filtered = call(get("/api/events/search").param("keyword","ecole avancee").param("city","TUNIS")
                .param("minCapacity","9").param("maxCapacity","12").param("size","1").param("sort","title,asc"),200);
        assertThat(filtered.path("totalElements").asLong()).isEqualTo(2);
        assertThat(filtered.path("totalPages").asLong()).isEqualTo(2);
        assertThat(filtered.path("content").get(0).path("id").asLong()).isEqualTo(first);
        var descending = call(get("/api/events/search").param("keyword","ecole avancee").param("size","1").param("sort","title,desc"),200);
        assertThat(descending.path("content").get(0).path("id").asLong()).isEqualTo(second);
        var next = call(get("/api/events/search").param("keyword","ecole avancee").param("page","1").param("size","1").param("sort","title,asc"),200);
        assertThat(next.path("last").asBoolean()).isTrue();
        assertThat(next.path("content").get(0).path("id").asLong()).isEqualTo(second);
        assertThat(call(get("/api/events/search").param("keyword","ecole avancee%"),200).path("totalElements").asLong()).isZero();
        jdbc.update("update health_events set start_date=?,end_date=? where id=?",LocalDateTime.now().minusDays(2),LocalDateTime.now().minusDays(1),second);
        assertThat(call(get("/api/events/search").param("keyword","ecole avancee").param("period","past"),200).path("totalElements").asLong()).isEqualTo(1);
        assertThat(call(get("/api/events/search").param("keyword","ecole avancee").param("period","upcoming"),200).path("totalElements").asLong()).isEqualTo(1);
        assertThat(status(get("/api/events/search").param("sort","title;drop,asc"))).isEqualTo(400);
        assertThat(status(get("/api/events/search").param("size","51"))).isEqualTo(400);
        assertThat(status(get("/api/events/search").param("minCapacity","12").param("maxCapacity","1"))).isEqualTo(400);
        assertThat(status(get("/api/events/search").param("startDate","2026-12-30").param("endDate","2026-12-01"))).isEqualTo(400);
        var patient = mvc.perform(get("/api/events/search").param("keyword","ecole avancee").with(jwt().jwt(j->j.subject("patient-token").tokenValue("patient-token"))
                .authorities(new SimpleGrantedAuthority("ROLE_PATIENT")))).andReturn().getResponse();
        assertThat(patient.getStatus()).isEqualTo(200);
        assertThat(json.readTree(patient.getContentAsString()).path("totalElements").asLong()).isEqualTo(1);
        assertThat(asUser(get("/api/events/statistics"),"patient-token","PATIENT")).isEqualTo(403);
        assertThat(asUser(get("/api/events/export"),"patient-token","PATIENT")).isEqualTo(403);
        assertThat(mvc.perform(get("/api/events/search")).andReturn().getResponse().getStatus()).isEqualTo(401);
        var stats = call(get("/api/events/statistics"),200);
        assertThat(stats.path("kpis").path("events").asLong()).isGreaterThanOrEqualTo(2);
        assertThat(stats.path("charts").size()).isEqualTo(8);
        var pdf = mvc.perform(get("/api/events/export").param("keyword","ecole avancee").with(jwt().jwt(j->j.subject("admin-test")).authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))).andReturn().getResponse();
        assertThat(pdf.getStatus()).isEqualTo(200);
        var reader = new com.lowagie.text.pdf.PdfReader(pdf.getContentAsByteArray());
        assertThat(reader.getNumberOfPages()).isPositive(); reader.close();
        var excel = mvc.perform(get("/api/events/export").param("keyword","ecole avancee").param("format","xlsx").param("size","1")
                .with(jwt().jwt(j->j.subject("admin-test")).authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))).andReturn().getResponse();
        assertThat(excel.getStatus()).isEqualTo(200);
        try(var book=new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(excel.getContentAsByteArray()))) {
            var sheet=book.getSheet("Résultats");
            assertThat(sheet.getLastRowNum()).isEqualTo(2);
            assertThat(sheet.getRow(1).getCell(0).getCellType()).isEqualTo(org.apache.poi.ss.usermodel.CellType.NUMERIC);
        }
        assertThat(jdbc.queryForObject("select count(*) from event_outbox",Long.class)).isEqualTo(outboxBefore);
    }

    @Test
    void advancedOwnershipAndCapacity() throws Exception {
        long event=published(3);
        long mission=createMission(event,2);
        long registration=call(post("/api/registrations").contentType("application/json").content(json.writeValueAsString(Map.of("eventId",event,"userId",1002))),201).path("id").asLong();
        call(patch("/api/registrations/{id}/confirm",registration),200);
        var result=call(get("/api/events/search").param("eventId",String.valueOf(event)).param("available","true"),200);
        assertThat(result.path("content").get(0).path("occupied").asLong()).isEqualTo(1);
        assertThat(result.path("content").get(0).path("availablePlaces").asLong()).isEqualTo(2);
        assertThat(call(get("/api/missions/search").param("eventId",String.valueOf(event)),200).path("content").get(0).path("id").asLong()).isEqualTo(mission);
        var foreign=mvc.perform(get("/api/registrations/search").param("eventId",String.valueOf(event)).with(jwt().jwt(j->j.subject("other-patient").tokenValue("other-patient")).authorities(new SimpleGrantedAuthority("ROLE_PATIENT")))).andReturn().getResponse();
        assertThat(foreign.getStatus()).isEqualTo(200);
        assertThat(json.readTree(foreign.getContentAsString()).path("totalElements").asLong()).isZero();
        var mine=mvc.perform(get("/api/registrations/search").param("eventId",String.valueOf(event)).with(jwt().jwt(j->j.subject("patient-token").tokenValue("patient-token")).authorities(new SimpleGrantedAuthority("ROLE_PATIENT")))).andReturn().getResponse();
        assertThat(mine.getStatus()).isEqualTo(200);
        assertThat(json.readTree(mine.getContentAsString()).path("totalElements").asLong()).isEqualTo(1);
        assertThat(asUser(get("/api/applications/search"),"patient-token","PATIENT")).isEqualTo(403);
        for(long userId:List.of(1003L,1004L)) {
            long r=call(post("/api/registrations").contentType("application/json").content(json.writeValueAsString(Map.of("eventId",event,"userId",userId))),201).path("id").asLong();
            call(patch("/api/registrations/{id}/confirm",r),200);
        }
        var full=call(get("/api/events/search").param("eventId",String.valueOf(event)).param("available","false"),200);
        assertThat(full.path("totalElements").asLong()).isEqualTo(1);
        assertThat(full.path("content").get(0).path("availablePlaces").asLong()).isZero();
    }

    @Test
    void statisticsPeriodAndPrivateExports() throws Exception {
        long event=published(4);
        long mission=createMission(event,2);
        long registration=call(post("/api/registrations").contentType("application/json").content(json.writeValueAsString(Map.of("eventId",event,"userId",1002))),201).path("id").asLong();
        call(patch("/api/registrations/{id}/confirm",registration),200);
        long application=call(post("/api/applications").contentType("application/json").content(json.writeValueAsString(Map.of("missionId",mission,"userId",1004))),201).path("id").asLong();
        jdbc.update("update health_events set start_date=?,end_date=? where id=?",LocalDateTime.of(2035,1,1,12,0),LocalDateTime.of(2035,1,1,16,0),event);
        jdbc.update("update event_registrations set registered_at=? where id=?",LocalDateTime.of(2035,1,1,12,0),registration);
        jdbc.update("update volunteer_applications set applied_at=? where id=?",LocalDateTime.of(2035,1,1,12,0),application);
        jdbc.update("update volunteer_missions set start_time=?,end_time=? where id=?",LocalDateTime.of(2035,1,1,13,0),LocalDateTime.of(2035,1,1,14,0),mission);
        var stats=call(get("/api/events/statistics").param("startDate","2035-01-01").param("endDate","2035-01-01"),200);
        assertThat(stats.path("kpis").path("events").asLong()).isEqualTo(1);
        assertThat(stats.path("kpis").path("registrations").asLong()).isEqualTo(1);
        assertThat(stats.path("kpis").path("pendingApplications").asLong()).isEqualTo(1);
        assertThat(stats.path("kpis").path("availableMissions").asLong()).isEqualTo(1);
        assertThat(stats.path("kpis").path("occupancy").asDouble()).isEqualTo(25.0);
        var report=mvc.perform(get("/api/events/statistics/export").param("startDate","2035-01-01").param("endDate","2035-01-01").param("format","xlsx")
                .with(jwt().jwt(j->j.subject("admin-test")).authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))).andReturn().getResponse();
        assertThat(report.getStatus()).isEqualTo(200);
        try(var book=new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(report.getContentAsByteArray()))) {
            var cells=new java.util.ArrayList<String>();
            for(var row:book.getSheet("Résultats"))for(var cell:row)if(cell.getCellType()==org.apache.poi.ss.usermodel.CellType.STRING)cells.add(cell.getStringCellValue());
            assertThat(cells).contains("Publié","En attente","Événements par statut");
        }
        assertThat(call(get("/api/events/statistics").param("startDate","2035-01-02").param("endDate","2035-01-02"),200)
                .path("kpis").path("occupancy").asDouble()).isZero();
        var foreign=mvc.perform(get("/api/registrations/export").param("eventId",String.valueOf(event)).param("format","xlsx")
                .with(jwt().jwt(j->j.subject("other-patient").tokenValue("other-patient")).authorities(new SimpleGrantedAuthority("ROLE_PATIENT")))).andReturn().getResponse();
        assertThat(foreign.getStatus()).isEqualTo(200);
        try(var book=new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(foreign.getContentAsByteArray()))) {
            assertThat(book.getSheet("Résultats").getLastRowNum()).isZero();
        }
        var own=mvc.perform(get("/api/applications/search").param("missionId",String.valueOf(mission))
                .with(jwt().jwt(j->j.subject("volunteer-token").tokenValue("volunteer-token")).authorities(new SimpleGrantedAuthority("ROLE_VOLUNTEER")))).andReturn().getResponse();
        assertThat(own.getStatus()).isEqualTo(200);
        assertThat(json.readTree(own.getContentAsString()).path("totalElements").asLong()).isEqualTo(1);
        assertThat(asUser(get("/api/events/statistics/export"),"volunteer-token","VOLUNTEER")).isEqualTo(403);
        assertThat(asUser(get("/api/events/search"),"patient-token","MODERATOR")).isEqualTo(403);
        jdbc.update("update volunteer_missions set start_time=?,end_time=? where id=?",LocalDateTime.now().minusMinutes(30),LocalDateTime.now().plusHours(1),mission);
        String today=LocalDateTime.now().toLocalDate().toString();
        assertThat(call(get("/api/events/statistics").param("startDate",today).param("endDate",today),200)
                .path("kpis").path("availableMissions").asLong()).isZero();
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

    @Autowired com.medilink.eventvolunteer.recommendation.EligibleMissions eligibleMissions;

    @Test
    void recommendationPreferencesAndEligibilityAreScopedToActiveVolunteer() throws Exception {
        var profile=new com.medilink.eventvolunteer.recommendation.VolunteerPreferences(
                List.of("Accueil"),List.of("Solidarité"),"Sfax",true,"Débutant",List.of(),null,null,List.of());
        var other=new com.medilink.eventvolunteer.recommendation.VolunteerPreferences(
                List.of("Logistique"),List.of(),"Tozeur",true,"Confirmé",List.of(),null,null,List.of());
        assertThat(asUser(put("/api/missions/preferences").contentType("application/json")
                .content(json.writeValueAsString(profile)), "volunteer-token","VOLUNTEER")).isEqualTo(200);
        assertThat(asUser(put("/api/missions/preferences").contentType("application/json")
                .content(json.writeValueAsString(other)), "other-volunteer","VOLUNTEER")).isEqualTo(200);
        var saved=mvc.perform(get("/api/missions/preferences").with(jwt().jwt(j->j.subject("volunteer-token").tokenValue("volunteer-token"))
                .authorities(new SimpleGrantedAuthority("ROLE_VOLUNTEER")))).andReturn().getResponse();
        assertThat(saved.getStatus()).isEqualTo(200);
        assertThat(json.readTree(saved.getContentAsString()).path("preferences").path("city").asString()).isEqualTo("Sfax");
        assertThat(asUser(get("/api/missions/preferences"), "patient-token","PATIENT")).isEqualTo(403);
        assertThat(asUser(get("/api/missions/preferences"), "suspended-volunteer","VOLUNTEER")).isEqualTo(403);
        assertThat(status(get("/api/missions/preferences"))).isEqualTo(403);
        assertThat(mvc.perform(get("/api/missions/preferences")).andReturn().getResponse().getStatus()).isEqualTo(401);
        assertThat(asUser(put("/api/missions/preferences").contentType("application/json")
                .content("{\"skills\":[\"secret@example.invalid\"],\"interests\":[],\"city\":\"\",\"experience\":\"Débutant\",\"days\":[],\"preferredTypes\":[]}"),
                "volunteer-token","VOLUNTEER")).isEqualTo(400);

        long event=published(10);
        jdbc.update("update health_events set city='Sfax' where id=?",event);
        long valid=createMission(event,2), full=createMission(event,1), already=createMission(event,2), rejected=createMission(event,2), expired=createMission(event,2);
        long accepted=enroll("applications","missionId",full,1005);
        call(patch("/api/applications/{id}/accept",accepted),200);
        enroll("applications","missionId",already,1004);
        long rejectedId=enroll("applications","missionId",rejected,1004);
        call(patch("/api/applications/{id}/reject",rejectedId),200);
        jdbc.update("update volunteer_missions set start_time=?,end_time=? where id=?",LocalDateTime.now().minusHours(2),LocalDateTime.now().minusHours(1),expired);
        long draft=createEvent(3);jdbc.update("update health_events set city='Sfax' where id=?",draft);
        long hidden=createMission(draft,2);
        long cancelledEvent=published(3);jdbc.update("update health_events set city='Sfax' where id=?",cancelledEvent);
        long cancelled=createMission(cancelledEvent,2);
        call(patch("/api/events/{id}/status",cancelledEvent).param("status","CANCELLED"),200);
        long far=createMission(published(3),2);
        assertThat(eligibleMissions.find(1004,profile,List.of(valid,full,already,rejected,expired,hidden,cancelled,far)))
                .extracting(com.medilink.eventvolunteer.recommendation.EligibleMissions.Mission::id).containsExactly(valid);
        var wrongDay=new com.medilink.eventvolunteer.recommendation.VolunteerPreferences(profile.skills(),profile.interests(),
                profile.city(),true,profile.experience(),List.of(start.plusDays(1).getDayOfWeek()),null,null,List.of());
        assertThat(eligibleMissions.find(1004,wrongDay,List.of(valid))).isEmpty();
        assertThat(asUser(post("/api/missions/recommendations").contentType("application/json").content("{\"consent\":true}"),
                "volunteer-token","VOLUNTEER")).isEqualTo(503);
        assertThat(asUser(post("/api/missions/recommendations").contentType("application/json").content("{\"consent\":false}"),
                "volunteer-token","VOLUNTEER")).isEqualTo(400);
        var current=mvc.perform(post("/api/missions/recommendations/availability").contentType("application/json")
                .content(json.writeValueAsString(Map.of("missionIds",List.of(valid,full,already))))
                .with(jwt().jwt(j -> j.subject("volunteer-token").tokenValue("volunteer-token"))
                        .authorities(new SimpleGrantedAuthority("ROLE_VOLUNTEER")))).andReturn().getResponse();
        assertThat(current.getStatus()).isEqualTo(200);
        assertThat(json.readTree(current.getContentAsString()).size()).isEqualTo(1);
        assertThat(json.readTree(current.getContentAsString()).get(0).path("id").asLong()).isEqualTo(valid);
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
