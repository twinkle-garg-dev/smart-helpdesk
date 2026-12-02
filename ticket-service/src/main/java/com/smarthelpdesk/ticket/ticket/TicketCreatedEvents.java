package com.smarthelpdesk.ticket.ticket;

import com.smarthelpdesk.ticket.events.TicketCreatedPayload;
import com.smarthelpdesk.ticket.events.TicketCreatedPayload.CategoryInfo;
import com.smarthelpdesk.ticket.events.TicketEvents;
import com.smarthelpdesk.ticket.events.Topics;
import com.smarthelpdesk.ticket.outbox.OutboxWriter;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Turns "a ticket was created" into its two outbox rows: ticket.created (for the AI Agent) and a
 * notification.send acknowledgement (for the customer). Must run inside the transaction that saved the ticket.
 */
@Component
class TicketCreatedEvents {

    private final OutboxWriter outbox;
    private final Clock clock;

    TicketCreatedEvents(OutboxWriter outbox, Clock clock) {
        this.outbox = outbox;
        this.clock = clock;
    }

    void record(Ticket ticket, TicketEventDataRepository.Customer customer, List<CategoryInfo> categories, UUID correlationId) {
        // Every tenant must have an 'Other' category (docs/DATABASE_SCHEMA.md): it is where tickets go when the
        // AI cannot classify them. Without it the event would break its schema and the AI Agent could not route
        // the ticket, so refuse here, loudly, and roll everything back.
        if (categories.stream().noneMatch(category -> "Other".equals(category.name()))) {
            throw new IllegalStateException("Tenant " + ticket.getTenantId() + " has no active 'Other' category");
        }

        Instant now = clock.instant();

        outbox.write(ticket.getId(), Topics.TICKET_CREATED, TicketEvents.ticketCreated(
                UUID.randomUUID(), now, ticket.getTenantId(), correlationId,
                new TicketCreatedPayload(
                        ticket.getId(), customer.id(), customer.firstName(),
                        ticket.getTitle(), ticket.getDescription(), categories)));

        outbox.write(ticket.getId(), Topics.NOTIFICATION_SEND, TicketEvents.ticketAcknowledged(
                UUID.randomUUID(), now, ticket.getTenantId(), correlationId,
                customer.id(), customer.email(), customer.firstName(), ticket.getId()));
    }
}
