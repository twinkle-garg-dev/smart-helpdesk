package com.smarthelpdesk.ticket.ticket;

import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

/** Query building blocks. A Specification (instead of one JPQL string with optional parameters) avoids PostgreSQL's "could not determine data type of parameter" error for null filters. */
final class TicketSpecifications {

    private TicketSpecifications() {
    }

    /**
     * A customer's own, non-deleted tickets in their tenant, optionally narrowed by status and by a
     * keyset cursor (rows strictly after the cursor in "created_at DESC, id DESC" order).
     */
    static Specification<Ticket> ownedBy(UUID tenantId, UUID userId, TicketStatus status, TicketCursor after) {
        return (root, query, cb) -> {
            List<Predicate> where = new ArrayList<>();
            where.add(cb.equal(root.get("tenantId"), tenantId));
            where.add(cb.equal(root.get("createdBy"), userId));
            where.add(cb.isNull(root.get("deletedAt")));
            if (status != null) {
                where.add(cb.equal(root.get("status"), status));
            }
            if (after != null) {
                where.add(cb.or(
                        cb.lessThan(root.get("createdAt"), after.createdAt()),
                        cb.and(
                                cb.equal(root.get("createdAt"), after.createdAt()),
                                cb.lessThan(root.<UUID>get("id"), after.id()))));
            }
            return cb.and(where.toArray(new Predicate[0]));
        };
    }
}
