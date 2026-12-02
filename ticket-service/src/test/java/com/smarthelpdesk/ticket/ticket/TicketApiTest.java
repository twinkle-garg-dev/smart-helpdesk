package com.smarthelpdesk.ticket.ticket;

import static com.smarthelpdesk.ticket.auth.JwtTestSupport.token;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smarthelpdesk.testsupport.PostgresTestConfig;
import com.smarthelpdesk.ticket.auth.JwtTestSupport;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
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

/**
 * M1 "done" criteria: a customer sees only their own tickets and never another tenant's.
 * Real HTTP, real signed JWTs (verified through the production JwtDecoder), real PostgreSQL (Testcontainers).
 * Rows are inserted with plain SQL, not through the API, so the tests do not trust the code under test.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(PostgresTestConfig.class)
class TicketApiTest {

    private static final String TICKETS = "/api/v1/tickets";

    @DynamicPropertySource
    static void jwks(DynamicPropertyRegistry registry) {
        registry.add("app.security.jwks-url", JwtTestSupport::jwksUrl);
    }

    @Autowired
    private TestRestTemplate rest;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private ObjectMapper json;

    private UUID tenantA;    // e.g. ShopKart
    private UUID tenantB;    // e.g. ABC College
    private UUID riya;       // customer in tenant A
    private UUID arjun;      // another customer in tenant A
    private UUID meera;      // customer in tenant B
    private UUID priya;      // staff in tenant A

    @BeforeEach
    void seedPeople() {
        jdbc.execute("TRUNCATE outbox, tickets, categories, team_members, teams, profiles, tenants, auth.users CASCADE");
        tenantA = insertTenant("shopkart");
        tenantB = insertTenant("abc-college");
        insertOtherCategory(tenantA);   // every tenant must have one; creating a ticket needs it for its event
        insertOtherCategory(tenantB);
        riya = insertUser(tenantA, "customer");
        arjun = insertUser(tenantA, "customer");
        meera = insertUser(tenantB, "customer");
        priya = insertUser(tenantA, "staff");
    }

    // ====================================== POST /tickets ======================================

    @Test
    void createsAnOpenTicketOwnedByTheCaller() throws Exception {
        ResponseEntity<String> response = post(riya, tenantA, "{\"title\":\"Payment failed\","
                + "\"description\":\"Money was deducted but no order\"}");

        assertThat(response.getStatusCode().value()).isEqualTo(201);
        JsonNode body = json.readTree(response.getBody());
        UUID id = UUID.fromString(body.get("id").asText());
        assertThat(response.getHeaders().getLocation()).hasToString(TICKETS + "/" + id);
        assertThat(body.get("title").asText()).isEqualTo("Payment failed");
        assertThat(body.get("status").asText()).isEqualTo("open");
        assertThat(body.get("priority").isNull()).isTrue();
        assertThat(body.get("created_at").asText()).isNotBlank();

        // what was really stored
        var row = jdbc.queryForMap("SELECT tenant_id, created_by, status::text AS status FROM tickets WHERE id = ?", id);
        assertThat(row.get("tenant_id")).isEqualTo(tenantA);
        assertThat(row.get("created_by")).isEqualTo(riya);
        assertThat(row.get("status")).isEqualTo("open");
    }

    @Test
    void ignoresIdentityFieldsInTheBody() throws Exception {
        String body = "{\"title\":\"Cannot log in\",\"description\":\"The reset email never arrives\","
                + "\"tenant_id\":\"" + tenantB + "\",\"created_by\":\"" + meera + "\",\"status\":\"resolved\"}";

        ResponseEntity<String> response = post(riya, tenantA, body);

        assertThat(response.getStatusCode().value()).isEqualTo(201);
        UUID id = UUID.fromString(json.readTree(response.getBody()).get("id").asText());
        var row = jdbc.queryForMap("SELECT tenant_id, created_by, status::text AS status FROM tickets WHERE id = ?", id);
        assertThat(row.get("tenant_id")).isEqualTo(tenantA);
        assertThat(row.get("created_by")).isEqualTo(riya);
        assertThat(row.get("status")).isEqualTo("open");
    }

    @Test
    void trimsSurroundingWhitespace() throws Exception {
        ResponseEntity<String> response = post(riya, tenantA,
                "{\"title\":\"   Login broken   \",\"description\":\"  cannot sign in since morning  \"}");

        JsonNode body = json.readTree(response.getBody());
        assertThat(body.get("title").asText()).isEqualTo("Login broken");
        assertThat(body.get("description").asText()).isEqualTo("cannot sign in since morning");
    }

    static Stream<Arguments> invalidBodies() {
        String valid10 = "ten chars!!";
        return Stream.of(
                arguments("title too short", "{\"title\":\"ab\",\"description\":\"" + valid10 + "\"}"),
                arguments("title too long", "{\"title\":\"" + "t".repeat(201) + "\",\"description\":\"" + valid10 + "\"}"),
                arguments("title blank", "{\"title\":\"     \",\"description\":\"" + valid10 + "\"}"),
                arguments("title missing", "{\"description\":\"" + valid10 + "\"}"),
                arguments("title padded to length 3 only by spaces", "{\"title\":\" ab \",\"description\":\"" + valid10 + "\"}"),
                arguments("description too short", "{\"title\":\"A title\",\"description\":\"too short\"}"),
                arguments("description too long", "{\"title\":\"A title\",\"description\":\"" + "d".repeat(5001) + "\"}"),
                arguments("description missing", "{\"title\":\"A title\"}"),
                arguments("title is not a string", "{\"title\":{\"a\":1},\"description\":\"" + valid10 + "\"}"),
                arguments("not json", "this is not json"),
                arguments("empty body", ""));
    }

    @ParameterizedTest(name = "{0} -> 400, nothing stored")
    @MethodSource("invalidBodies")
    void rejectsInvalidInput(String description, String body) throws Exception {
        ResponseEntity<String> response = post(riya, tenantA, body);

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(json.readTree(response.getBody()).at("/error/code").asText()).isEqualTo("VALIDATION_ERROR");
        assertThat(ticketCount()).isZero();
    }

    @Test
    void acceptsTheExactBoundaryLengths() {
        String body = "{\"title\":\"" + "t".repeat(200) + "\",\"description\":\"" + "d".repeat(5000) + "\"}";
        String min = "{\"title\":\"abc\",\"description\":\"" + "d".repeat(10) + "\"}";

        assertThat(post(riya, tenantA, body).getStatusCode().value()).isEqualTo(201);
        assertThat(post(riya, tenantA, min).getStatusCode().value()).isEqualTo(201);
    }

    @Test
    void createRequiresAToken() {
        ResponseEntity<String> response = send(HttpMethod.POST, TICKETS, null,
                "{\"title\":\"A title\",\"description\":\"A description\"}");

        assertThat(response.getStatusCode().value()).isEqualTo(401);
        assertThat(ticketCount()).isZero();
    }

    @Test
    void staffCannotCreateTickets() throws Exception {
        ResponseEntity<String> response = send(HttpMethod.POST, TICKETS, staffToken(priya, tenantA),
                "{\"title\":\"A title\",\"description\":\"A description\"}");

        assertThat(response.getStatusCode().value()).isEqualTo(403);
        assertThat(json.readTree(response.getBody()).at("/error/code").asText()).isEqualTo("FORBIDDEN");
        assertThat(ticketCount()).isZero();
    }

    // ====================================== GET /tickets =======================================

    @Test
    void listShowsOnlyTheCallersOwnTickets() throws Exception {
        UUID mine1 = insertTicket(tenantA, riya, "My first", "open", Instant.parse("2026-11-01T10:00:00Z"));
        UUID mine2 = insertTicket(tenantA, riya, "My second", "open", Instant.parse("2026-11-02T10:00:00Z"));
        insertTicket(tenantA, arjun, "Colleague in my tenant", "open", Instant.now());
        insertTicket(tenantB, meera, "Other tenant", "open", Instant.now());

        JsonNode page = json.readTree(get(riya, tenantA, TICKETS).getBody());

        assertThat(ids(page)).containsExactlyInAnyOrder(mine1, mine2);
    }

    @Test
    void eachCustomerOnlySeesTheirOwnTicketsEvenWithTheSameTitles() throws Exception {
        insertTicket(tenantA, riya, "Same title", "open", Instant.now());
        insertTicket(tenantA, arjun, "Same title", "open", Instant.now());
        UUID theirs = insertTicket(tenantB, meera, "Same title", "open", Instant.now());

        assertThat(ids(json.readTree(get(meera, tenantB, TICKETS).getBody()))).containsExactly(theirs);
        assertThat(ids(json.readTree(get(riya, tenantA, TICKETS).getBody()))).hasSize(1).doesNotContain(theirs);
        assertThat(ids(json.readTree(get(arjun, tenantA, TICKETS).getBody()))).hasSize(1).doesNotContain(theirs);
    }

    @Test
    void listIsNewestFirst() throws Exception {
        UUID oldest = insertTicket(tenantA, riya, "oldest", "open", Instant.parse("2026-11-01T10:00:00Z"));
        UUID newest = insertTicket(tenantA, riya, "newest", "open", Instant.parse("2026-11-03T10:00:00Z"));
        UUID middle = insertTicket(tenantA, riya, "middle", "open", Instant.parse("2026-11-02T10:00:00Z"));

        JsonNode page = json.readTree(get(riya, tenantA, TICKETS).getBody());

        assertThat(ids(page)).containsExactly(newest, middle, oldest);
        assertThat(page.get("next_cursor").isNull()).isTrue();
    }

    @Test
    void paginatesWithoutGapsOrRepeats() throws Exception {
        // Two tickets share the same created_at, so the id tie-breaker is exercised.
        Instant sameMoment = Instant.parse("2026-11-05T10:00:00Z");
        List<UUID> all = new ArrayList<>();
        all.add(insertTicket(tenantA, riya, "ticket 1", "open", Instant.parse("2026-11-01T10:00:00Z")));
        all.add(insertTicket(tenantA, riya, "ticket 2", "open", Instant.parse("2026-11-02T10:00:00Z")));
        all.add(insertTicket(tenantA, riya, "ticket 3", "open", sameMoment));
        all.add(insertTicket(tenantA, riya, "ticket 4", "open", sameMoment));
        all.add(insertTicket(tenantA, riya, "ticket 5", "open", Instant.parse("2026-11-09T10:00:00Z")));

        List<UUID> seen = new ArrayList<>();
        List<Integer> pageSizes = new ArrayList<>();
        String cursor = null;
        for (int guard = 0; guard < 10; guard++) {
            String path = TICKETS + "?limit=2" + (cursor == null ? "" : "&cursor=" + cursor);
            JsonNode page = json.readTree(get(riya, tenantA, path).getBody());
            seen.addAll(ids(page));
            pageSizes.add(page.get("data").size());
            cursor = page.get("next_cursor").isNull() ? null : page.get("next_cursor").asText();
            if (cursor == null) {
                break;
            }
        }

        assertThat(pageSizes).containsExactly(2, 2, 1);
        assertThat(seen).doesNotHaveDuplicates().containsExactlyInAnyOrderElementsOf(all);
        assertThat(cursor).isNull();
    }

    @Test
    void aCursorCannotBeUsedToReadSomeoneElsesTickets() throws Exception {
        for (int i = 0; i < 3; i++) {
            insertTicket(tenantA, riya, "riya " + i, "open", Instant.now().minusSeconds(100 + i));
        }
        UUID meerasTicket = insertTicket(tenantB, meera, "meera", "open", Instant.now().minusSeconds(500));
        String cursor = json.readTree(get(riya, tenantA, TICKETS + "?limit=1").getBody()).get("next_cursor").asText();

        // Meera uses Riya's cursor: she still only gets her own tickets.
        JsonNode page = json.readTree(get(meera, tenantB, TICKETS + "?cursor=" + cursor).getBody());

        assertThat(ids(page)).containsExactly(meerasTicket);
    }

    @Test
    void filtersByStatus() throws Exception {
        UUID open = insertTicket(tenantA, riya, "still open", "open", Instant.now());
        UUID resolved = insertTicket(tenantA, riya, "was resolved", "resolved", Instant.now());

        assertThat(ids(json.readTree(get(riya, tenantA, TICKETS + "?status=resolved").getBody())))
                .containsExactly(resolved);
        assertThat(ids(json.readTree(get(riya, tenantA, TICKETS + "?status=open").getBody())))
                .containsExactly(open);
    }

    @Test
    void rejectsAnUnknownStatus() throws Exception {
        ResponseEntity<String> response = get(riya, tenantA, TICKETS + "?status=banana");

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(json.readTree(response.getBody()).at("/error/code").asText()).isEqualTo("VALIDATION_ERROR");
    }

    @Test
    void limitMustBePositiveAndIsCappedAt100() throws Exception {
        insertTicket(tenantA, riya, "one", "open", Instant.now());

        ResponseEntity<String> zero = get(riya, tenantA, TICKETS + "?limit=0");
        assertThat(zero.getStatusCode().value()).isEqualTo(400);
        assertThat(json.readTree(zero.getBody()).at("/error/code").asText()).isEqualTo("INVALID_LIMIT");
        assertThat(get(riya, tenantA, TICKETS + "?limit=-5").getStatusCode().value()).isEqualTo(400);
        assertThat(get(riya, tenantA, TICKETS + "?limit=1000").getStatusCode().value()).isEqualTo(200);
        assertThat(get(riya, tenantA, TICKETS + "?limit=abc").getStatusCode().value()).isEqualTo(400);
    }

    @Test
    void rejectsAGarbageCursor() throws Exception {
        ResponseEntity<String> response = get(riya, tenantA, TICKETS + "?cursor=garbage");

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(json.readTree(response.getBody()).at("/error/code").asText()).isEqualTo("INVALID_CURSOR");
    }

    @Test
    void listHidesSoftDeletedTickets() throws Exception {
        UUID kept = insertTicket(tenantA, riya, "kept", "open", Instant.now());
        UUID deleted = insertTicket(tenantA, riya, "deleted", "open", Instant.now());
        jdbc.update("UPDATE tickets SET deleted_at = now() WHERE id = ?", deleted);

        assertThat(ids(json.readTree(get(riya, tenantA, TICKETS).getBody()))).containsExactly(kept);
    }

    @Test
    void listIsEmptyForACustomerWithoutTickets() throws Exception {
        JsonNode page = json.readTree(get(riya, tenantA, TICKETS).getBody());

        assertThat(page.get("data")).isEmpty();
        assertThat(page.get("next_cursor").isNull()).isTrue();
    }

    @Test
    void listRequiresAToken() {
        assertThat(send(HttpMethod.GET, TICKETS, null, null).getStatusCode().value()).isEqualTo(401);
    }

    @Test
    void staffGetForbiddenOnTheCustomerList() {
        insertTicket(tenantA, riya, "customer ticket", "open", Instant.now());

        assertThat(send(HttpMethod.GET, TICKETS, staffToken(priya, tenantA), null).getStatusCode().value())
                .isEqualTo(403);
    }

    // =================================== GET /tickets/{id} =====================================

    @Test
    void returnsTheCallersOwnTicketWithoutStaffOnlyFields() throws Exception {
        UUID id = insertTicket(tenantA, riya, "Payment failed", "open", Instant.parse("2026-11-01T10:00:00Z"));
        // fill every staff-only / internal column, to prove none of it reaches the customer
        jdbc.update("UPDATE tickets SET ai_summary = 'secret summary', ai_suggested_reply = 'secret reply',"
                + " ai_confidence = 0.91, resolved_by = 'ai', sla_due_at = now() WHERE id = ?", id);

        ResponseEntity<String> response = get(riya, tenantA, TICKETS + "/" + id);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        JsonNode body = json.readTree(response.getBody());
        assertThat(body.get("id").asText()).isEqualTo(id.toString());
        assertThat(body.get("title").asText()).isEqualTo("Payment failed");
        assertThat(body.get("status").asText()).isEqualTo("open");
        for (String forbidden : List.of("ai_summary", "ai_suggested_reply", "ai_confidence", "resolved_by",
                "team_id", "assigned_to", "sla_due_at", "tenant_id", "created_by", "deleted_at")) {
            assertThat(body.has(forbidden)).as("field %s must not be exposed", forbidden).isFalse();
        }
        assertThat(response.getBody()).doesNotContain("secret");
    }

    @Test
    void anotherCustomerInTheSameTenantGets404() throws Exception {
        UUID rarasTicket = insertTicket(tenantA, riya, "Riya's ticket", "open", Instant.now());

        ResponseEntity<String> response = get(arjun, tenantA, TICKETS + "/" + rarasTicket);

        assertThat(response.getStatusCode().value()).isEqualTo(404);
        assertThat(json.readTree(response.getBody()).at("/error/code").asText()).isEqualTo("TICKET_NOT_FOUND");
    }

    @Test
    void aCustomerOfAnotherTenantGets404() throws Exception {
        UUID rarasTicket = insertTicket(tenantA, riya, "Riya's ticket", "open", Instant.now());

        ResponseEntity<String> response = get(meera, tenantB, TICKETS + "/" + rarasTicket);

        assertThat(response.getStatusCode().value()).isEqualTo(404);
        assertThat(json.readTree(response.getBody()).at("/error/code").asText()).isEqualTo("TICKET_NOT_FOUND");
    }

    @Test
    void aNotFoundTicketLooksIdenticalToSomeoneElsesTicket() throws Exception {
        UUID rarasTicket = insertTicket(tenantA, riya, "Riya's ticket", "open", Instant.now());

        String someoneElses = errorMessage(get(meera, tenantB, TICKETS + "/" + rarasTicket));
        String missing = errorMessage(get(meera, tenantB, TICKETS + "/" + UUID.randomUUID()));

        assertThat(someoneElses).isEqualTo(missing);   // existence is not revealed
    }

    @Test
    void aTokenClaimingTheWrongTenantStillCannotReadTheTicket() {
        // Riya's ticket belongs to tenant A. A token for Riya's user id but tenant B finds nothing,
        // because every query filters by the tenant from the token as well as the owner.
        UUID id = insertTicket(tenantA, riya, "Riya's ticket", "open", Instant.now());

        assertThat(get(riya, tenantB, TICKETS + "/" + id).getStatusCode().value()).isEqualTo(404);
    }

    @Test
    void aSoftDeletedTicketIs404() {
        UUID id = insertTicket(tenantA, riya, "deleted", "open", Instant.now());
        jdbc.update("UPDATE tickets SET deleted_at = now() WHERE id = ?", id);

        assertThat(get(riya, tenantA, TICKETS + "/" + id).getStatusCode().value()).isEqualTo(404);
    }

    @Test
    void aMalformedIdIs400() {
        assertThat(get(riya, tenantA, TICKETS + "/not-a-uuid").getStatusCode().value()).isEqualTo(400);
    }

    @Test
    void getByIdRequiresAToken() {
        UUID id = insertTicket(tenantA, riya, "mine", "open", Instant.now());

        assertThat(send(HttpMethod.GET, TICKETS + "/" + id, null, null).getStatusCode().value()).isEqualTo(401);
    }

    @Test
    void staffGetForbiddenOnTheCustomerTicketEndpoint() {
        UUID id = insertTicket(tenantA, riya, "mine", "open", Instant.now());

        assertThat(send(HttpMethod.GET, TICKETS + "/" + id, staffToken(priya, tenantA), null).getStatusCode().value())
                .isEqualTo(403);
    }

    // ========================================= helpers =========================================

    private ResponseEntity<String> get(UUID user, UUID tenant, String path) {
        return send(HttpMethod.GET, path, customerToken(user, tenant), null);
    }

    private ResponseEntity<String> post(UUID user, UUID tenant, String body) {
        return send(HttpMethod.POST, TICKETS, customerToken(user, tenant), body);
    }

    private ResponseEntity<String> send(HttpMethod method, String path, String bearerToken, String body) {
        HttpHeaders headers = new HttpHeaders();
        if (bearerToken != null) {
            headers.setBearerAuth(bearerToken);
        }
        headers.setContentType(MediaType.APPLICATION_JSON);
        return rest.exchange(path, method, new HttpEntity<>(body, headers), String.class);
    }

    private static String customerToken(UUID user, UUID tenant) {
        return token().claim("sub", user.toString()).claim("tenant_id", tenant.toString()).es256();
    }

    private static String staffToken(UUID user, UUID tenant) {
        return token().staff().claim("sub", user.toString()).claim("tenant_id", tenant.toString()).es256();
    }

    private static List<UUID> ids(JsonNode page) {
        List<UUID> ids = new ArrayList<>();
        page.get("data").forEach(t -> ids.add(UUID.fromString(t.get("id").asText())));
        return ids;
    }

    private String errorMessage(ResponseEntity<String> response) throws Exception {
        JsonNode error = json.readTree(response.getBody()).get("error");
        return response.getStatusCode().value() + "/" + error.get("code").asText() + "/" + error.get("message").asText();
    }

    private int ticketCount() {
        Integer count = jdbc.queryForObject("SELECT count(*) FROM tickets", Integer.class);
        return count == null ? 0 : count;
    }

    private void insertOtherCategory(UUID tenant) {
        UUID team = UUID.randomUUID();
        jdbc.update("INSERT INTO teams (id, tenant_id, name) VALUES (?, ?, 'General')", team, tenant);
        jdbc.update("INSERT INTO categories (tenant_id, team_id, name, description, sla_hours, allow_auto_resolve)"
                + " VALUES (?, ?, 'Other', 'Anything else', 48, false)", tenant, team);
    }

    private UUID insertTenant(String slug) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO tenants (id, name, slug) VALUES (?, ?, ?)", id, slug, slug);
        return id;
    }

    /** Inserts the auth.users stub row and the profile that the Supabase sign-up trigger would create. */
    private UUID insertUser(UUID tenant, String userType) {
        UUID id = UUID.randomUUID();
        String email = id + "@example.test";
        jdbc.update("INSERT INTO auth.users (id, email) VALUES (?, ?)", id, email);
        jdbc.update("INSERT INTO profiles (id, tenant_id, email, user_type) VALUES (?, ?, ?, ?::user_type)",
                id, tenant, email, userType);
        return id;
    }

    private UUID insertTicket(UUID tenant, UUID owner, String title, String status, Instant createdAt) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO tickets (id, tenant_id, created_by, title, description, status, created_at)"
                        + " VALUES (?, ?, ?, ?, 'a long enough description', ?::ticket_status, ?)",
                id, tenant, owner, title, status, Timestamp.from(createdAt));
        return id;
    }
}
