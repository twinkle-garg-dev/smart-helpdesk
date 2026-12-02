package com.smarthelpdesk.ticket.outbox;

import static com.smarthelpdesk.ticket.auth.JwtTestSupport.token;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.smarthelpdesk.testsupport.PostgresTestConfig;
import com.smarthelpdesk.ticket.auth.JwtTestSupport;
import com.smarthelpdesk.ticket.events.EventSchemas;
import com.smarthelpdesk.ticket.events.TicketEvents;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.IllegalTransactionStateException;

/**
 * M3 part 2: creating a ticket writes its two events to the outbox in the SAME transaction (ADR-007), so
 * the ticket and its events are saved together or not at all. Kafka is not involved yet: these tests look at
 * the database, which is where an event must already be safe before any broker is reached.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(PostgresTestConfig.class)
class TicketOutboxTest {

    private static final String TICKETS = "/api/v1/tickets";
    private static final String VALID_BODY = "{\"title\":\"Payment failed\",\"description\":\"Money was deducted but no order\"}";

    @DynamicPropertySource
    static void jwks(DynamicPropertyRegistry registry) {
        registry.add("app.security.jwks-url", JwtTestSupport::jwksUrl);
    }

    @Autowired
    private TestRestTemplate rest;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private OutboxWriter outboxWriter;

    private UUID tenantA;
    private UUID tenantB;
    private UUID riya;       // customer of tenant A, first name Riya
    private UUID priya;      // staff of tenant A

    @BeforeEach
    void seed() {
        jdbc.execute("TRUNCATE outbox, tickets, categories, team_members, teams, profiles, tenants, auth.users CASCADE");
        tenantA = insertTenant("shopkart");
        tenantB = insertTenant("abc-college");

        UUID teamA = insertTeam(tenantA);
        insertCategory(tenantA, teamA, "Payment", "Payments, refunds, failed transactions", true, true);
        insertCategory(tenantA, teamA, "Other", "Anything else", false, true);
        insertCategory(tenantA, teamA, "Retired", "No longer offered", true, false);   // inactive: must not appear
        UUID teamB = insertTeam(tenantB);
        insertCategory(tenantB, teamB, "Admissions", "Admissions queries", true, true); // other tenant: must not appear
        insertCategory(tenantB, teamB, "Other", "Anything else", false, true);

        riya = insertUser(tenantA, "customer", "Riya");
        priya = insertUser(tenantA, "staff", "Priya");
    }

    // ============================================================== what gets written

    @Test
    void creatingATicketWritesBothEventsToTheOutboxAndNothingIsPublishedYet() {
        ResponseEntity<String> response = create(riya, tenantA, VALID_BODY, null);

        assertThat(response.getStatusCode().value()).isEqualTo(201);
        UUID ticketId = onlyTicketId();
        List<Map<String, Object>> rows = outboxRows();
        assertThat(rows).hasSize(2);
        assertThat(rows).extracting(r -> r.get("topic")).containsExactlyInAnyOrder("ticket.created", "notification.send");
        for (Map<String, Object> row : rows) {
            assertThat(row.get("aggregate_id")).as("Kafka key = the ticket id").isEqualTo(ticketId);
            assertThat(row.get("published_at")).as("nothing is published by the request").isNull();
            assertThat(row.get("attempts")).isEqualTo(0);
            assertThat(row.get("event_type")).as("event type equals the topic").isEqualTo(row.get("topic"));
        }
    }

    @Test
    void theOutboxRowIdIsTheEventIdSoConsumersCanDeduplicateOnIt() {
        create(riya, tenantA, VALID_BODY, null);

        for (Map<String, Object> row : outboxRows()) {
            JsonNode event = EventSchemas.parse((String) row.get("payload"));
            assertThat(event.get("event_id").asText()).isEqualTo(row.get("id").toString());
        }
        assertThat(outboxRows()).extracting(r -> r.get("id")).doesNotHaveDuplicates();
    }

    @Test
    void bothStoredEventsAreValidAgainstTheSharedSchemas() {
        create(riya, tenantA, VALID_BODY, null);

        for (Map<String, Object> row : outboxRows()) {
            JsonNode event = EventSchemas.parse((String) row.get("payload"));
            String schema = row.get("topic") + ".v1.json";
            assertThat(EventSchemas.validate(schema, event)).as(schema).isEmpty();
            assertThat(EventSchemas.validate("envelope.v1.json", event)).isEmpty();
        }
    }

    @Test
    void ticketCreatedCarriesTheTicketTheCustomerAndOnlyThisTenantsActiveCategories() {
        create(riya, tenantA, "{\"title\":\"  Payment failed  \",\"description\":\"  Money was deducted but no order  \"}", null);

        JsonNode event = event("ticket.created");
        assertThat(event.get("tenant_id").asText()).isEqualTo(tenantA.toString());
        assertThat(event.at("/payload/ticket_id").asText()).isEqualTo(onlyTicketId().toString());
        assertThat(event.at("/payload/customer_id").asText()).isEqualTo(riya.toString());
        assertThat(event.at("/payload/customer_first_name").asText()).isEqualTo("Riya");
        assertThat(event.at("/payload/title").asText()).isEqualTo("Payment failed");            // trimmed, like the ticket
        assertThat(event.at("/payload/description").asText()).isEqualTo("Money was deducted but no order");

        JsonNode categories = event.at("/payload/categories");
        assertThat(categories).hasSize(2);
        assertThat(categories.get(0).get("name").asText()).isEqualTo("Other");           // ordered by name
        assertThat(categories.get(0).get("allow_auto_resolve").asBoolean()).isFalse();
        assertThat(categories.get(1).get("name").asText()).isEqualTo("Payment");
        assertThat(categories.get(1).get("allow_auto_resolve").asBoolean()).isTrue();
        assertThat(categories.get(1).get("description").asText()).isEqualTo("Payments, refunds, failed transactions");
        assertThat(event.toString()).doesNotContain("Admissions").doesNotContain("Retired");
    }

    @Test
    void theAcknowledgementIsAddressedToTheCustomerWithTheirContactDetails() {
        create(riya, tenantA, VALID_BODY, null);

        JsonNode event = event("notification.send");
        assertThat(event.get("tenant_id").asText()).isEqualTo(tenantA.toString());
        assertThat(event.at("/payload/notification_type").asText()).isEqualTo("ticket_acknowledged");
        assertThat(event.at("/payload/user_id").asText()).isEqualTo(riya.toString());
        assertThat(event.at("/payload/email").asText()).isEqualTo(emailOf(riya));
        assertThat(event.at("/payload/first_name").asText()).isEqualTo("Riya");
        assertThat(event.at("/payload/ticket_id").asText()).isEqualTo(onlyTicketId().toString());
        assertThat(event.at("/payload/channels")).extracting(JsonNode::asText).containsExactly("in_app", "email");
    }

    @Test
    void theRequestsCorrelationIdIsCarriedIntoBothEvents() {
        UUID correlationId = UUID.randomUUID();

        ResponseEntity<String> response = create(riya, tenantA, VALID_BODY, correlationId.toString());

        assertThat(response.getHeaders().getFirst("X-Correlation-Id")).isEqualTo(correlationId.toString());
        assertThat(event("ticket.created").get("correlation_id").asText()).isEqualTo(correlationId.toString());
        assertThat(event("notification.send").get("correlation_id").asText()).isEqualTo(correlationId.toString());
    }

    @Test
    void whenTheClientSendsNoCorrelationIdTheOneWeGenerateIsUsed() {
        ResponseEntity<String> response = create(riya, tenantA, VALID_BODY, null);

        String generated = response.getHeaders().getFirst("X-Correlation-Id");
        assertThat(event("ticket.created").get("correlation_id").asText()).isEqualTo(generated);
        assertThat(UUID.fromString(generated)).isNotNull();
    }

    @Test
    void occurredAtIsTheTimeOfTheRequest() {
        Instant before = Instant.now().truncatedTo(ChronoUnit.MILLIS);

        create(riya, tenantA, VALID_BODY, null);

        Instant after = Instant.now();
        for (String topic : List.of("ticket.created", "notification.send")) {
            Instant occurredAt = Instant.parse(event(topic).get("occurred_at").asText());
            assertThat(occurredAt).isBetween(before, after);
        }
    }

    @Test
    void eachTicketGetsItsOwnTwoEvents() {
        create(riya, tenantA, VALID_BODY, null);
        create(riya, tenantA, "{\"title\":\"Second problem\",\"description\":\"Another long enough description\"}", null);

        assertThat(outboxRows()).hasSize(4);
        assertThat(jdbc.queryForList("SELECT aggregate_id FROM outbox GROUP BY aggregate_id HAVING count(*) = 2")).hasSize(2);
    }

    @Test
    void aTenantsEventsNeverContainAnotherTenantsCategories() {
        UUID meera = insertUser(tenantB, "customer", "Meera");

        create(meera, tenantB, VALID_BODY, null);

        JsonNode categories = event("ticket.created").at("/payload/categories");
        assertThat(categories).extracting(c -> c.get("name").asText()).containsExactly("Admissions", "Other");
        assertThat(categories.toString()).doesNotContain("Payment");   // tenant A's category
    }

    // ============================================================ when nothing may be written

    @Test
    void aRejectedRequestWritesNoEvents() {
        assertThat(create(riya, tenantA, "{\"title\":\"ab\",\"description\":\"short\"}", null).getStatusCode().value()).isEqualTo(400);
        assertThat(create(priya, tenantA, VALID_BODY, null).getStatusCode().value()).isEqualTo(403);   // staff
        assertThat(post(null, VALID_BODY, null).getStatusCode().value()).isEqualTo(401);

        assertThat(ticketCount()).isZero();
        assertThat(outboxRows()).isEmpty();
    }

    @Test
    void aTokenWhoseTenantDoesNotMatchTheProfileCreatesNothing() throws Exception {
        // Riya's user id with tenant B's id: the profile belongs to tenant A, so the ticket and events are refused.
        ResponseEntity<String> response = create(riya, tenantB, VALID_BODY, null);

        assertThat(response.getStatusCode().value()).isEqualTo(404);
        assertThat(ticketCount()).isZero();
        assertThat(outboxRows()).isEmpty();
    }

    @Test
    void aTenantWithoutAnOtherCategoryCannotReceiveTicketsBecauseItsEventWouldBreakTheContract() {
        UUID noOther = insertTenant("no-other");
        UUID customer = insertUser(noOther, "customer", "Nia");
        insertCategory(noOther, insertTeam(noOther), "Billing", "Billing", true, true);

        ResponseEntity<String> response = create(customer, noOther, VALID_BODY, null);

        assertThat(response.getStatusCode().value()).isEqualTo(500);
        assertThat(ticketCount()).isZero();
        assertThat(outboxRows()).isEmpty();
    }

    // ====================================================== all or nothing (the point of the outbox)

    @Test
    void ifWritingTheSecondEventFailsTheTicketAndTheFirstEventAreRolledBackToo() {
        jdbc.execute("""
                CREATE FUNCTION fail_notification_row() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN RAISE EXCEPTION 'simulated failure while writing the notification event'; END $$""");
        jdbc.execute("""
                CREATE TRIGGER fail_notification BEFORE INSERT ON outbox
                FOR EACH ROW WHEN (NEW.topic = 'notification.send') EXECUTE FUNCTION fail_notification_row()""");
        try {
            ResponseEntity<String> response = create(riya, tenantA, VALID_BODY, null);

            assertThat(response.getStatusCode().value()).isEqualTo(500);
            assertThat(ticketCount()).as("no ticket without its events").isZero();
            assertThat(outboxRows()).as("no event without its ticket").isEmpty();
        } finally {
            jdbc.execute("DROP TRIGGER fail_notification ON outbox");
            jdbc.execute("DROP FUNCTION fail_notification_row()");
        }
    }

    @Test
    void ifTheCommitItselfFailsNothingIsSaved() {
        // A deferred constraint trigger fires only at COMMIT, after the ticket and both events were inserted.
        jdbc.execute("""
                CREATE FUNCTION fail_at_commit() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN RAISE EXCEPTION 'simulated failure at commit'; END $$""");
        jdbc.execute("""
                CREATE CONSTRAINT TRIGGER fail_commit AFTER INSERT ON outbox
                DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION fail_at_commit()""");
        try {
            ResponseEntity<String> response = create(riya, tenantA, VALID_BODY, null);

            assertThat(response.getStatusCode().value()).isEqualTo(500);
            assertThat(ticketCount()).isZero();
            assertThat(outboxRows()).isEmpty();
        } finally {
            jdbc.execute("DROP TRIGGER fail_commit ON outbox");
            jdbc.execute("DROP FUNCTION fail_at_commit()");
        }
    }

    @Test
    void theWriterRefusesToWriteOutsideATransactionSoAnEventCannotExistWithoutItsBusinessChange() {
        var event = TicketEvents.ticketAcknowledged(UUID.randomUUID(), Instant.now(), tenantA, UUID.randomUUID(),
                riya, "riya@example.test", "Riya", UUID.randomUUID());

        assertThatThrownBy(() -> outboxWriter.write(UUID.randomUUID(), "notification.send", event))
                .isInstanceOf(IllegalTransactionStateException.class);

        assertThat(outboxRows()).isEmpty();
    }

    // ========================================================================== helpers

    private ResponseEntity<String> create(UUID user, UUID tenant, String body, String correlationId) {
        String bearer = token().claim("sub", user.toString()).claim("tenant_id", tenant.toString())
                .claim("user_type", isStaff(user) ? "staff" : "customer").es256();
        return post(bearer, body, correlationId);
    }

    private ResponseEntity<String> post(String bearer, String body, String correlationId) {
        HttpHeaders headers = new HttpHeaders();
        if (bearer != null) {
            headers.setBearerAuth(bearer);
        }
        if (correlationId != null) {
            headers.add("X-Correlation-Id", correlationId);
        }
        headers.setContentType(MediaType.APPLICATION_JSON);
        return rest.exchange(TICKETS, HttpMethod.POST, new HttpEntity<>(body, headers), String.class);
    }

    private boolean isStaff(UUID user) {
        return user.equals(priya);
    }

    private List<Map<String, Object>> outboxRows() {
        return jdbc.queryForList("SELECT id, aggregate_id, event_type, topic, payload::text AS payload, published_at, attempts"
                + " FROM outbox ORDER BY topic");
    }

    private JsonNode event(String topic) {
        String payload = jdbc.queryForObject("SELECT payload::text FROM outbox WHERE topic = ?", String.class, topic);
        return EventSchemas.parse(payload);
    }

    private UUID onlyTicketId() {
        return jdbc.queryForObject("SELECT id FROM tickets", UUID.class);
    }

    private int ticketCount() {
        Integer count = jdbc.queryForObject("SELECT count(*) FROM tickets", Integer.class);
        return count == null ? 0 : count;
    }

    private String emailOf(UUID user) {
        return jdbc.queryForObject("SELECT email FROM profiles WHERE id = ?", String.class, user);
    }

    private UUID insertTenant(String slug) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO tenants (id, name, slug) VALUES (?, ?, ?)", id, slug, slug);
        return id;
    }

    private UUID insertTeam(UUID tenant) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO teams (id, tenant_id, name) VALUES (?, ?, 'Support')", id, tenant);
        return id;
    }

    private void insertCategory(UUID tenant, UUID team, String name, String description, boolean autoResolve, boolean active) {
        jdbc.update("INSERT INTO categories (tenant_id, team_id, name, description, sla_hours, allow_auto_resolve, is_active)"
                + " VALUES (?, ?, ?, ?, 24, ?, ?)", tenant, team, name, description, autoResolve, active);
    }

    private UUID insertUser(UUID tenant, String userType, String firstName) {
        UUID id = UUID.randomUUID();
        String email = firstName.toLowerCase() + "." + id + "@example.test";
        jdbc.update("INSERT INTO auth.users (id, email) VALUES (?, ?)", id, email);
        jdbc.update("INSERT INTO profiles (id, tenant_id, email, first_name, user_type) VALUES (?, ?, ?, ?, ?::user_type)",
                id, tenant, email, firstName, userType);
        return id;
    }
}
