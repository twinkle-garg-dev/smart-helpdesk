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
    private final TicketEventDataRepository eventData;
    private final TicketCreatedEvents createdEvents;

    public TicketService(TicketRepository tickets, TicketEventDataRepository eventData, TicketCreatedEvents createdEvents) {
        this.tickets = tickets;
        this.eventData = eventData;
        this.createdEvents = createdEvents;
    }

    /**
     * Creates an 'open' ticket owned by the caller; tenant and owner come from {@link CurrentUser} (the JWT).
     *
     * In the SAME transaction it writes two outbox rows (ticket.created and a notification.send
     * acknowledgement), so either the ticket and both events are saved, or nothing is (ADR-007). Kafka is not
     * touched here: the outbox relay publishes the rows later, so ticket creation works while Kafka is down.
     *
     * @param correlationId the id of the request, carried into both events
     */
    @Transactional
    public Ticket create(CurrentUser user, CreateTicketRequest request, UUID correlationId) {
        Permissions.requireCustomer(user);

        // Read first: a token whose tenant does not match the user's profile is rejected before anything is written.
        var customer = eventData.findCustomer(user.userId(), user.tenantId())
                .orElseThrow(() -> new ResourceNotFoundException("PROFILE_NOT_FOUND", "Profile not found"));
        var categories = eventData.findActiveCategories(user.tenantId());

        Ticket ticket = tickets.saveAndFlush(
                Ticket.open(user.tenantId(), user.userId(), request.title(), request.description()));
        createdEvents.record(ticket, customer, categories, correlationId);
        return ticket;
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
