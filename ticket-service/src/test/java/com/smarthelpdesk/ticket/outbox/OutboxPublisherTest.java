package com.smarthelpdesk.ticket.outbox;

import static com.smarthelpdesk.ticket.auth.JwtTestSupport.token;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.fasterxml.jackson.databind.JsonNode;
import com.smarthelpdesk.testsupport.ApacheKafkaContainer;
import com.smarthelpdesk.testsupport.KafkaTestConfig;
import com.smarthelpdesk.testsupport.PostgresTestConfig;
import com.smarthelpdesk.testsupport.TestConsumer;
import com.smarthelpdesk.ticket.auth.JwtTestSupport;
import com.smarthelpdesk.ticket.events.EventJson;
import com.smarthelpdesk.ticket.events.EventSchemas;
import com.smarthelpdesk.ticket.events.TicketEvents;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;


/**
 * M3 part 3: the publisher, against a real Kafka broker and a real PostgreSQL (both throwaway containers).
 * Rows are inserted with plain SQL, so each test controls exactly what is pending. Most tests use a topic
 * of their own, so messages from different tests cannot be mixed up.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import({PostgresTestConfig.class, KafkaTestConfig.class})
class OutboxPublisherTest {

    private static final Duration SHORT = Duration.ofSeconds(2);
    private static final Duration LONG = Duration.ofSeconds(30);

    @DynamicPropertySource
    static void jwks(DynamicPropertyRegistry registry) {
        registry.add("app.security.jwks-url", JwtTestSupport::jwksUrl);
    }

    @Autowired
    private OutboxPublisher publisher;
    @Autowired
    private OutboxRepository outboxRepository;
    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;
    @Autowired
    private Clock clock;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private ApacheKafkaContainer kafka;
    @Autowired
    private TestRestTemplate rest;
    @Autowired
    private ApplicationContext context;

    private final UUID tenant = UUID.randomUUID();
    private final UUID customer = UUID.randomUUID();
    private boolean kafkaPaused;

    @BeforeEach
    void cleanOutbox() {
        jdbc.execute("TRUNCATE outbox");
    }

    @AfterEach
    void makeSureKafkaIsRunningAgain() {
        if (kafkaPaused) {
            resumeKafka();
        }
    }

    // ================================================================================ delivery

    @Test
    void sendsEachPendingRowToItsTopicKeyedByTheTicketId() {
        String topicA = newTopic();
        String topicB = newTopic();
        UUID ticket = UUID.randomUUID();
        UUID idA = insertPending(topicA, ticket, Instant.parse("2026-12-01T10:00:00Z"));
        UUID idB = insertPending(topicB, ticket, Instant.parse("2026-12-01T10:00:00Z"));

        assertThat(publisher.publishPending()).isEqualTo(2);

        try (TestConsumer consumer = new TestConsumer(kafka.getBootstrapServers(), topicA, topicB)) {
            List<ConsumerRecord<String, String>> records = consumer.readUntil(r -> r.size() >= 2, LONG);
            assertThat(records).hasSize(2);
            for (ConsumerRecord<String, String> record : records) {
                assertThat(record.key()).as("Kafka key = ticket id, so one ticket's events stay in order").isEqualTo(ticket.toString());
                UUID expectedId = record.topic().equals(topicA) ? idA : idB;
                assertThat(eventId(record)).isEqualTo(expectedId);
                assertThat(EventSchemas.parse(record.value())).isEqualTo(EventSchemas.parse(storedPayload(expectedId)));
            }
        }
        assertThat(pendingCount()).isZero();
        assertThat(attempts(idA)).isZero();
        assertThat(publishedAt(idA)).isNotNull();
    }

    @Test
    void doesNotSendARowAgainOnceItIsMarkedPublished() {
        String topic = newTopic();
        insertPending(topic, UUID.randomUUID(), Instant.now());

        assertThat(publisher.publishPending()).isEqualTo(1);
        assertThat(publisher.publishPending()).isZero();
        assertThat(publisher.publishPending()).isZero();

        try (TestConsumer consumer = new TestConsumer(kafka.getBootstrapServers(), topic)) {
            assertThat(consumer.readFor(SHORT)).as("exactly one message, not three").hasSize(1);
        }
    }

    @Test
    void sendsTheRowsOfOneTicketInTheOrderTheyWereWritten() {
        String topic = newTopic();
        UUID ticket = UUID.randomUUID();
        Instant t0 = Instant.parse("2026-12-01T10:00:00Z");
        // inserted out of order on purpose: the order comes from created_at, not from insertion
        UUID third = insertPending(topic, ticket, t0.plusSeconds(2));
        UUID first = insertPending(topic, ticket, t0);
        UUID second = insertPending(topic, ticket, t0.plusSeconds(1));

        assertThat(publisher.publishPending()).isEqualTo(3);

        try (TestConsumer consumer = new TestConsumer(kafka.getBootstrapServers(), topic)) {
            List<ConsumerRecord<String, String>> records = consumer.readUntil(r -> r.size() >= 3, LONG);
            assertThat(records).extracting(this::eventId).containsExactly(first, second, third);
        }
    }

    @Test
    void sendsAtMostOneBatchPerPoll() {
        OutboxPublisher small = new OutboxPublisher(outboxRepository, kafkaTemplate, clock, new OutboxProperties(true, 500, 2, 10_000));
        String topic = newTopic();
        for (int i = 0; i < 5; i++) {
            insertPending(topic, UUID.randomUUID(), Instant.parse("2026-12-01T10:00:00Z").plusSeconds(i));
        }

        assertThat(List.of(small.publishPending(), small.publishPending(), small.publishPending(), small.publishPending()))
                .containsExactly(2, 2, 1, 0);
    }

    @Test
    void aTicketCreatedThroughTheApiIsPublishedAsTwoValidEventsKeyedByTheTicketId() {
        UUID tenantId = insertTenantWithOtherCategory();
        UUID user = insertCustomer(tenantId, "Riya");
        String bearer = token().claim("sub", user.toString()).claim("tenant_id", tenantId.toString()).es256();
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(bearer);
        headers.setContentType(MediaType.APPLICATION_JSON);

        ResponseEntity<String> response = rest.exchange("/api/v1/tickets", HttpMethod.POST,
                new HttpEntity<>("{\"title\":\"Payment failed\",\"description\":\"Money was deducted but no order\"}", headers), String.class);
        assertThat(response.getStatusCode().value()).isEqualTo(201);
        String ticketId = EventSchemas.parse(response.getBody()).get("id").asText();
        assertThat(pendingCount()).isEqualTo(2);

        assertThat(publisher.publishPending()).isEqualTo(2);

        try (TestConsumer consumer = new TestConsumer(kafka.getBootstrapServers(), "ticket.created", "notification.send")) {
            List<ConsumerRecord<String, String>> records = consumer.readUntil(r -> matching(r, ticketId).size() >= 2, LONG);
            List<ConsumerRecord<String, String>> ours = matching(records, ticketId);
            assertThat(ours).extracting(ConsumerRecord::topic).containsExactlyInAnyOrder("ticket.created", "notification.send");
            for (ConsumerRecord<String, String> record : ours) {
                assertThat(EventSchemas.validate(record.topic() + ".v1.json", EventSchemas.parse(record.value())))
                        .as("what a consumer receives must satisfy the contract").isEmpty();
            }
        }
        assertThat(pendingCount()).isZero();
    }

    // ============================================================================ Kafka is down

    @Test
    void whenKafkaIsDownTheRowStaysPendingTheFailureIsCountedAndNothingIsThrown() {
        UUID id = insertPending(newTopic(), UUID.randomUUID(), Instant.now());

        pauseKafka();
        int published = publisher.publishPending();

        assertThat(published).isZero();
        assertThat(publishedAt(id)).as("not marked: it has NOT been delivered").isNull();
        assertThat(attempts(id)).isEqualTo(1);
        assertThat(pendingCount()).isEqualTo(1);
    }

    @Test
    void aFailureStopsThePollSoLaterRowsCannotOvertakeAnEarlierOne() {
        String topic = newTopic();
        UUID ticket = UUID.randomUUID();
        Instant t0 = Instant.parse("2026-12-01T10:00:00Z");
        UUID first = insertPending(topic, ticket, t0);
        UUID second = insertPending(topic, ticket, t0.plusSeconds(1));
        UUID third = insertPending(topic, ticket, t0.plusSeconds(2));

        pauseKafka();
        publisher.publishPending();

        assertThat(attempts(first)).as("only the row that was tried").isEqualTo(1);
        assertThat(attempts(second)).isZero();
        assertThat(attempts(third)).isZero();
    }

    @Test
    void afterKafkaComesBackEverythingPendingIsPublishedAndNothingIsLost() {
        String topic = newTopic();
        UUID ticket = UUID.randomUUID();
        Instant t0 = Instant.parse("2026-12-01T10:00:00Z");
        Set<UUID> expected = new HashSet<>();
        for (int i = 0; i < 5; i++) {
            expected.add(insertPending(topic, ticket, t0.plusSeconds(i)));
        }

        pauseKafka();
        assertThat(publisher.publishPending()).isZero();     // the outage
        resumeKafka();
        await().atMost(LONG).pollInterval(Duration.ofMillis(500)).until(() -> {
            publisher.publishPending();                        // what the relay does every poll
            return pendingCount() == 0;
        });

        try (TestConsumer consumer = new TestConsumer(kafka.getBootstrapServers(), topic)) {
            List<ConsumerRecord<String, String>> records = consumer.readUntil(r -> distinctIds(r).containsAll(expected), LONG);
            // At-least-once: a request that was in flight when Kafka froze may also have been stored, so a
            // duplicate is allowed. A missing event is not.
            assertThat(distinctIds(records)).isEqualTo(expected);
        }
    }

    // =================================================================== at-least-once is real

    @Test
    void aCrashBetweenSendingAndMarkingRedeliversTheSameEventWithTheSameId() throws Exception {
        String topic = newTopic();
        UUID ticket = UUID.randomUUID();
        UUID id = insertPending(topic, ticket, Instant.now());
        // What "Kafka confirmed, then the process died before marking the row" leaves behind: the message is
        // in Kafka, and the row is still pending.
        kafkaTemplate.send(topic, ticket.toString(), storedPayload(id)).get();
        assertThat(pendingCount()).isEqualTo(1);

        assertThat(publisher.publishPending()).isEqualTo(1);   // the restarted relay sends it again

        try (TestConsumer consumer = new TestConsumer(kafka.getBootstrapServers(), topic)) {
            List<ConsumerRecord<String, String>> records = consumer.readUntil(r -> r.size() >= 2, LONG);
            assertThat(records).as("delivered twice").hasSize(2);
            assertThat(records).extracting(this::eventId).containsOnly(id);          // same event_id: consumers dedupe on it
            assertThat(records.get(0).value()).isEqualTo(records.get(1).value());     // and the content is identical
        }
    }

    @Test
    void theScheduledRelayIsNotCreatedWhenItIsSwitchedOff() {
        assertThat(context.getBeansOfType(OutboxRelay.class)).isEmpty();
        assertThat(context.getBeansOfType(OutboxPublisher.class)).hasSize(1);   // the publisher itself always exists
    }

    // ================================================================================ helpers

    private static String newTopic() {
        return "test." + UUID.randomUUID();
    }

    private UUID insertPending(String topic, UUID aggregateId, Instant createdAt) {
        UUID eventId = UUID.randomUUID();
        String payload = EventJson.toJson(TicketEvents.ticketAcknowledged(
                eventId, createdAt, tenant, UUID.randomUUID(), customer, "riya@example.com", "Riya", aggregateId));
        jdbc.update("INSERT INTO outbox (id, aggregate_id, event_type, topic, payload, created_at) VALUES (?, ?, ?, ?, ?::jsonb, ?)",
                eventId, aggregateId, "notification.send", topic, payload, Timestamp.from(createdAt));
        return eventId;
    }

    private String storedPayload(UUID id) {
        return jdbc.queryForObject("SELECT payload::text FROM outbox WHERE id = ?", String.class, id);
    }

    private int pendingCount() {
        Integer count = jdbc.queryForObject("SELECT count(*) FROM outbox WHERE published_at IS NULL", Integer.class);
        return count == null ? 0 : count;
    }

    private Integer attempts(UUID id) {
        return jdbc.queryForObject("SELECT attempts FROM outbox WHERE id = ?", Integer.class, id);
    }

    private Timestamp publishedAt(UUID id) {
        return jdbc.queryForObject("SELECT published_at FROM outbox WHERE id = ?", Timestamp.class, id);
    }

    private UUID eventId(ConsumerRecord<String, String> record) {
        return UUID.fromString(EventSchemas.parse(record.value()).get("event_id").asText());
    }

    private Set<UUID> distinctIds(List<ConsumerRecord<String, String>> records) {
        Set<UUID> ids = new HashSet<>();
        records.forEach(r -> ids.add(eventId(r)));
        return ids;
    }

    private static List<ConsumerRecord<String, String>> matching(List<ConsumerRecord<String, String>> records, String ticketId) {
        List<ConsumerRecord<String, String>> matches = new ArrayList<>();
        for (ConsumerRecord<String, String> record : records) {
            JsonNode event = EventSchemas.parse(record.value());
            if (ticketId.equals(event.at("/payload/ticket_id").asText())) {
                matches.add(record);
            }
        }
        return Collections.unmodifiableList(matches);
    }

    /** Freezes the broker: connections open but nothing answers, like a hung or unreachable Kafka. */
    private void pauseKafka() {
        kafka.getDockerClient().pauseContainerCmd(kafka.getContainerId()).exec();
        kafkaPaused = true;
    }

    private void resumeKafka() {
        kafka.getDockerClient().unpauseContainerCmd(kafka.getContainerId()).exec();
        kafkaPaused = false;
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

    private UUID insertCustomer(UUID tenantId, String firstName) {
        UUID id = UUID.randomUUID();
        String email = firstName.toLowerCase() + "." + id + "@example.test";
        jdbc.update("INSERT INTO auth.users (id, email) VALUES (?, ?)", id, email);
        jdbc.update("INSERT INTO profiles (id, tenant_id, email, first_name, user_type) VALUES (?, ?, ?, ?, 'customer')",
                id, tenantId, email, firstName);
        return id;
    }
}
