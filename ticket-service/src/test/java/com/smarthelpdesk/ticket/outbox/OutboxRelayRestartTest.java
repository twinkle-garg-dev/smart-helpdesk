package com.smarthelpdesk.ticket.outbox;

import static com.smarthelpdesk.ticket.auth.JwtTestSupport.token;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.fasterxml.jackson.databind.JsonNode;
import com.smarthelpdesk.testsupport.ApacheKafkaContainer;
import com.smarthelpdesk.testsupport.KafkaTestConfig;
import com.smarthelpdesk.testsupport.PostgresTestConfig;
import com.smarthelpdesk.testsupport.TestConsumer;
import com.smarthelpdesk.ticket.TicketServiceApplication;
import com.smarthelpdesk.ticket.auth.JwtTestSupport;
import com.smarthelpdesk.ticket.events.EventSchemas;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;


/**
 * The M3 "done" criterion: stopping the service between the database commit and the publish loses no events.
 *
 * "The service" here is a whole Spring Boot application. The first one (the test's own context) has the relay
 * switched off, which is exactly the state of a service that crashed right after committing: tickets and their
 * events are in the database and nothing has reached Kafka. Then a second, brand-new application is started
 * against the same database and Kafka with the relay on, like a restart, and must publish everything.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import({PostgresTestConfig.class, KafkaTestConfig.class})
class OutboxRelayRestartTest {

    @DynamicPropertySource
    static void jwks(DynamicPropertyRegistry registry) {
        registry.add("app.security.jwks-url", JwtTestSupport::jwksUrl);
    }

    @Autowired
    private TestRestTemplate rest;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private PostgreSQLContainer<?> postgres;
    @Autowired
    private ApacheKafkaContainer kafka;

    @Test
    void eventsCommittedBeforeACrashArePublishedAfterTheServiceRestarts() {
        // ---- the service runs, takes two tickets, and "crashes" before its relay ever publishes
        jdbc.execute("TRUNCATE outbox, tickets, categories, team_members, teams, profiles, tenants, auth.users CASCADE");
        UUID tenant = insertTenantWithOtherCategory();
        UUID user = insertCustomer(tenant);
        createTicket(user, tenant, "First problem", "The first description is long enough");
        createTicket(user, tenant, "Second problem", "The second description is long enough");

        Set<UUID> expected = pendingEventIds();
        assertThat(expected).as("2 tickets x 2 events, safe in the database").hasSize(4);

        try (TestConsumer consumer = new TestConsumer(kafka.getBootstrapServers(), "ticket.created", "notification.send")) {
            assertThat(idsIn(consumer.readFor(Duration.ofSeconds(2)), expected))
                    .as("nothing has reached Kafka yet").isEmpty();
        }

        // ---- the service restarts: a new application, same database, same Kafka, relay ON
        try (ConfigurableApplicationContext restarted = new SpringApplicationBuilder(TicketServiceApplication.class)
                .profiles("test")
                .run("--server.port=0",
                        "--spring.main.banner-mode=off",
                        "--outbox.relay.enabled=true",
                        "--outbox.relay.poll-interval-ms=200",
                        "--spring.datasource.url=" + postgres.getJdbcUrl(),
                        "--spring.datasource.username=" + postgres.getUsername(),
                        "--spring.datasource.password=" + postgres.getPassword(),
                        "--spring.kafka.bootstrap-servers=" + kafka.getBootstrapServers())) {

            assertThat(restarted.getBeansOfType(OutboxRelay.class)).as("the restarted service runs the relay").hasSize(1);
            await().atMost(Duration.ofSeconds(30)).pollInterval(Duration.ofMillis(300))
                    .until(() -> pendingEventIds().isEmpty());
        }

        // ---- every event arrived, each exactly once (nothing went wrong during the restart itself)
        try (TestConsumer consumer = new TestConsumer(kafka.getBootstrapServers(), "ticket.created", "notification.send")) {
            List<ConsumerRecord<String, String>> records = consumer.readUntil(r -> idsIn(r, expected).size() >= 4, Duration.ofSeconds(30));
            List<UUID> received = records.stream().map(OutboxRelayRestartTest::eventId).filter(expected::contains).toList();

            assertThat(received).containsExactlyInAnyOrderElementsOf(expected);
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM outbox WHERE published_at IS NOT NULL", Integer.class)).isEqualTo(4);
        assertThat(jdbc.queryForObject("SELECT max(attempts) FROM outbox", Integer.class)).as("no failed attempts").isZero();
    }

    // ========================================================================= helpers

    private void createTicket(UUID user, UUID tenant, String title, String description) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token().claim("sub", user.toString()).claim("tenant_id", tenant.toString()).es256());
        headers.setContentType(MediaType.APPLICATION_JSON);
        int status = rest.exchange("/api/v1/tickets", HttpMethod.POST,
                new HttpEntity<>("{\"title\":\"" + title + "\",\"description\":\"" + description + "\"}", headers), String.class)
                .getStatusCode().value();
        assertThat(status).isEqualTo(201);
    }

    private Set<UUID> pendingEventIds() {
        return new HashSet<>(jdbc.queryForList("SELECT id FROM outbox WHERE published_at IS NULL", UUID.class));
    }

    private static UUID eventId(ConsumerRecord<String, String> record) {
        JsonNode event = EventSchemas.parse(record.value());
        return UUID.fromString(event.get("event_id").asText());
    }

    private static Set<UUID> idsIn(List<ConsumerRecord<String, String>> records, Set<UUID> wanted) {
        Set<UUID> found = new HashSet<>();
        for (ConsumerRecord<String, String> record : records) {
            UUID id = eventId(record);
            if (wanted.contains(id)) {
                found.add(id);
            }
        }
        return found;
    }

    private UUID insertTenantWithOtherCategory() {
        UUID tenantId = UUID.randomUUID();
        UUID team = UUID.randomUUID();
        jdbc.update("INSERT INTO tenants (id, name, slug) VALUES (?, 'T', ?)", tenantId, "t-" + tenantId);
        jdbc.update("INSERT INTO teams (id, tenant_id, name) VALUES (?, ?, 'General')", team, tenantId);
        jdbc.update("INSERT INTO categories (tenant_id, team_id, name, description, sla_hours, allow_auto_resolve)"
                + " VALUES (?, ?, 'Other', 'Anything else', 48, false)", tenantId, team);
        return tenantId;
    }

    private UUID insertCustomer(UUID tenantId) {
        UUID id = UUID.randomUUID();
        String email = "riya." + id + "@example.test";
        jdbc.update("INSERT INTO auth.users (id, email) VALUES (?, ?)", id, email);
        jdbc.update("INSERT INTO profiles (id, tenant_id, email, first_name, user_type) VALUES (?, ?, ?, 'Riya', 'customer')",
                id, tenantId, email);
        return id;
    }
}
