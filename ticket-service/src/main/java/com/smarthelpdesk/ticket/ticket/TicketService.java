package com.smarthelpdesk.ticket.ticket;

import com.smarthelpdesk.ticket.auth.CurrentUser;
import com.smarthelpdesk.ticket.auth.Permissions;
import com.smarthelpdesk.ticket.common.CursorPage;
import com.smarthelpdesk.ticket.common.InvalidRequestException;
import com.smarthelpdesk.ticket.common.ResourceNotFoundException;
import com.smarthelpdesk.ticket.ticket.dto.CreateTicketRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Customer-scope ticket use cases (M1). Business rules live here, not in the controller. Staff views of
 * tickets (queue, assigned to me) arrive with M8; until then staff get 403 on these endpoints.
 */
@Service
public class TicketService {

    static final int DEFAULT_LIMIT = 20;
    static final int MAX_LIMIT = 100;

    private final TicketRepository tickets;

    public TicketService(TicketRepository tickets) {
        this.tickets = tickets;
    }

    /**
     * Creates an 'open' ticket owned by the caller. tenant and owner come from {@link CurrentUser} (the JWT).
     * The ticket.created / notification.send events are written to the outbox from M3, not here.
     */
    @Transactional
    public Ticket create(CurrentUser user, CreateTicketRequest request) {
        Permissions.requireCustomer(user);
        return tickets.saveAndFlush(
                Ticket.open(user.tenantId(), user.userId(), request.title(), request.description()));
    }

    /** The caller's own tickets, newest first, one page at a time. */
    @Transactional(readOnly = true)
    public CursorPage<Ticket> list(CurrentUser user, TicketStatus status, String cursor, Integer limit) {
        Permissions.requireCustomer(user);
        int pageSize = normalizeLimit(limit);
        TicketCursor after = cursor == null ? null : TicketCursor.decode(cursor);

        Sort newestFirst = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")); // id breaks ties
        // Ask for one row more than the page size: if it exists there is a next page.
        List<Ticket> rows = tickets.findBy(
                TicketSpecifications.ownedBy(user.tenantId(), user.userId(), status, after),
                query -> query.sortBy(newestFirst).limit(pageSize + 1).all());

        boolean hasNext = rows.size() > pageSize;
        List<Ticket> page = hasNext ? rows.subList(0, pageSize) : rows;
        String nextCursor = hasNext ? TicketCursor.of(page.get(page.size() - 1)).encode() : null;
        return new CursorPage<>(page, nextCursor);
    }

    /** One of the caller's own tickets. Someone else's ticket is indistinguishable from a missing one: 404. */
    @Transactional(readOnly = true)
    public Ticket get(CurrentUser user, UUID id) {
        Permissions.requireCustomer(user);
        return tickets
                .findByIdAndTenantIdAndCreatedByAndDeletedAtIsNull(id, user.tenantId(), user.userId())
                .orElseThrow(() -> new ResourceNotFoundException("TICKET_NOT_FOUND", "Ticket not found"));
    }

    private static int normalizeLimit(Integer limit) {
        if (limit == null) {
            return DEFAULT_LIMIT;
        }
        if (limit < 1) {
            throw new InvalidRequestException("INVALID_LIMIT", "limit must be at least 1");
        }
        return Math.min(limit, MAX_LIMIT);
    }
}
