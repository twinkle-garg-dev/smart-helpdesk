package com.smarthelpdesk.ticket;

import com.smarthelpdesk.testsupport.PostgresTestConfig;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * Proves the Flyway migrations create the schema from docs/DATABASE_SCHEMA.md and that its key
 * constraints hold. Starting the context already runs every migration; a broken one fails here.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestConfig.class)
class SchemaMigrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    private UUID tenantId;
    private UUID teamId;

    @BeforeEach
    void cleanAndCreateBaseRows() {
        jdbc.execute("TRUNCATE tickets, categories, team_members, teams, profiles, tenants, auth.users CASCADE");
        tenantId = UUID.randomUUID();
        teamId = UUID.randomUUID();
        jdbc.update("INSERT INTO tenants (id, name, slug) VALUES (?, 'T', 't')", tenantId);
        jdbc.update("INSERT INTO teams (id, tenant_id, name) VALUES (?, ?, 'Team A')", teamId, tenantId);
    }

    @Test
    void allTablesFromTheSchemaDocExist() {
        List<String> tables = jdbc.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'", String.class);

        assertThat(tables).contains("tenants", "profiles", "teams", "team_members", "categories",
                "tickets", "ticket_messages", "reviews", "outbox", "processed_events");
    }

    @Test
    void ticketTitleLengthIsEnforced() {
        UUID user = createProfile("customer");

        assertThatThrownBy(() -> insertTicket(user, "ab", "a valid description"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertTicket(user, "valid title", "short"))
                .isInstanceOf(DataIntegrityViolationException.class);
        insertTicket(user, "valid title", "a valid description"); // no exception
    }

    @Test
    void ticketStartsAsOpen() {
        UUID user = createProfile("customer");
        insertTicket(user, "valid title", "a valid description");

        String status = jdbc.queryForObject("SELECT status::text FROM tickets", String.class);
        assertThat(status).isEqualTo("open");
    }

    @Test
    void onlyOneAdminPerTeam() {
        UUID first = createProfile("staff");
        UUID second = createProfile("staff");
        jdbc.update("INSERT INTO team_members (team_id, user_id, role) VALUES (?, ?, 'admin')", teamId, first);

        assertThatThrownBy(() ->
                jdbc.update("INSERT INTO team_members (team_id, user_id, role) VALUES (?, ?, 'admin')", teamId, second))
                .isInstanceOf(DataIntegrityViolationException.class);
        // a second plain member is fine
        jdbc.update("INSERT INTO team_members (team_id, user_id, role) VALUES (?, ?, 'member')", teamId, second);
    }

    @Test
    void categoryNameIsUniquePerTenant() {
        jdbc.update("INSERT INTO categories (tenant_id, team_id, name, sla_hours) VALUES (?, ?, 'Other', 48)", tenantId, teamId);

        assertThatThrownBy(() ->
                jdbc.update("INSERT INTO categories (tenant_id, team_id, name, sla_hours) VALUES (?, ?, 'Other', 48)", tenantId, teamId))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void aiMessagesHaveNoSenderAndHumanMessagesDo() {
        UUID user = createProfile("customer");
        UUID ticket = insertTicket(user, "valid title", "a valid description");

        // human message without a sender is rejected
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO ticket_messages (ticket_id, sender_type, body) VALUES (?, 'customer', 'hi')", ticket))
                .isInstanceOf(DataIntegrityViolationException.class);
        // AI message with a sender is rejected
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO ticket_messages (ticket_id, sender_type, sender_id, body) VALUES (?, 'ai', ?, 'hi')", ticket, user))
                .isInstanceOf(DataIntegrityViolationException.class);
        // valid combinations
        jdbc.update("INSERT INTO ticket_messages (ticket_id, sender_type, body) VALUES (?, 'ai', 'hi')", ticket);
        jdbc.update("INSERT INTO ticket_messages (ticket_id, sender_type, sender_id, body) VALUES (?, 'customer', ?, 'hi')", ticket, user);
    }

    @Test
    void reviewStarsAreBetweenOneAndFiveAndOnlyOncePerTicket() {
        UUID user = createProfile("customer");
        UUID ticket = insertTicket(user, "valid title", "a valid description");

        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO reviews (ticket_id, user_id, stars) VALUES (?, ?, 6)", ticket, user))
                .isInstanceOf(DataIntegrityViolationException.class);
        jdbc.update("INSERT INTO reviews (ticket_id, user_id, stars) VALUES (?, ?, 5)", ticket, user);
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO reviews (ticket_id, user_id, stars) VALUES (?, ?, 4)", ticket, user))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void outboxHasPartialIndexForUnpublishedRows() {
        String definition = jdbc.queryForObject(
                "SELECT indexdef FROM pg_indexes WHERE indexname = 'idx_outbox_unpublished'", String.class);

        assertThat(definition).contains("WHERE (published_at IS NULL)");
    }

    // --- helpers -----------------------------------------------------------------------------

    private UUID createProfile(String userType) {
        UUID id = UUID.randomUUID();
        String email = id + "@example.test";
        jdbc.update("INSERT INTO auth.users (id, email) VALUES (?, ?)", id, email);
        jdbc.update("INSERT INTO profiles (id, tenant_id, email, user_type) VALUES (?, ?, ?, ?::user_type)",
                id, tenantId, email, userType);
        return id;
    }

    private UUID insertTicket(UUID createdBy, String title, String description) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO tickets (id, tenant_id, created_by, title, description) VALUES (?, ?, ?, ?, ?)",
                id, tenantId, createdBy, title, description);
        return id;
    }
}
