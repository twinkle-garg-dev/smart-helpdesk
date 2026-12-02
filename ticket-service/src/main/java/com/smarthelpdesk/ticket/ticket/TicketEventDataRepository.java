package com.smarthelpdesk.ticket.ticket;

import com.smarthelpdesk.ticket.events.TicketCreatedPayload.CategoryInfo;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Reads what a ticket.created / notification.send event needs besides the ticket itself: the customer's
 * contact details and the tenant's categories. Every query filters by tenant_id (golden rule 4), so an event
 * can never contain another tenant's data.
 */
@Repository
class TicketEventDataRepository {

    /** The ticket owner as the events need them (email is copied into profiles at sign-up, ADR-017). */
    record Customer(UUID id, String email, String firstName) {
    }

    private final JdbcClient jdbc;

    TicketEventDataRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Empty when the user has no profile in that tenant. */
    Optional<Customer> findCustomer(UUID userId, UUID tenantId) {
        return jdbc.sql("SELECT id, email, first_name FROM profiles WHERE id = :userId AND tenant_id = :tenantId")
                .param("userId", userId)
                .param("tenantId", tenantId)
                .query((rs, rowNum) -> new Customer(
                        rs.getObject("id", UUID.class), rs.getString("email"), rs.getString("first_name")))
                .optional();
    }

    /** The tenant's active categories, in a fixed order (by name) so the same data always gives the same event. */
    List<CategoryInfo> findActiveCategories(UUID tenantId) {
        return jdbc.sql("""
                        SELECT name, description, allow_auto_resolve
                        FROM categories
                        WHERE tenant_id = :tenantId AND is_active
                        ORDER BY name
                        """)
                .param("tenantId", tenantId)
                .query((rs, rowNum) -> new CategoryInfo(
                        rs.getString("name"), rs.getString("description"), rs.getBoolean("allow_auto_resolve")))
                .list();
    }
}
