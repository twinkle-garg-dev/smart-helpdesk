package com.smarthelpdesk.ticket.events;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

/**
 * Builds the events Ticket Service publishes when a ticket is created. Pure functions: everything the event
 * needs is passed in, so the result depends only on the arguments (easy to test against the JSON Schemas).
 */
public final class TicketEvents {

    public static final int VERSION = 1;

    private TicketEvents() {
    }

    /** ticket.created: asks the AI Agent to analyse the ticket. */
    public static EventEnvelope<TicketCreatedPayload> ticketCreated(
            UUID eventId, Instant occurredAt, UUID tenantId, UUID correlationId, TicketCreatedPayload payload) {
        return envelope(eventId, Topics.TICKET_CREATED, occurredAt, tenantId, correlationId, payload);
    }

    /** notification.send of type ticket_acknowledged: the instant "we received your ticket" message. */
    public static EventEnvelope<NotificationSendPayload> ticketAcknowledged(
            UUID eventId, Instant occurredAt, UUID tenantId, UUID correlationId,
            UUID userId, String email, String firstName, UUID ticketId) {
        NotificationSendPayload payload = new NotificationSendPayload(
                NotificationSendPayload.TICKET_ACKNOWLEDGED,
                userId,
                email,
                firstName,
                ticketId,
                "We received your ticket",
                "Your ticket has been registered.",
                List.of(NotificationSendPayload.CHANNEL_IN_APP, NotificationSendPayload.CHANNEL_EMAIL));
        return envelope(eventId, Topics.NOTIFICATION_SEND, occurredAt, tenantId, correlationId, payload);
    }

    private static <T> EventEnvelope<T> envelope(
            UUID eventId, String eventType, Instant occurredAt, UUID tenantId, UUID correlationId, T payload) {
        // Milliseconds are plenty for event time and keep the JSON tidy.
        return new EventEnvelope<>(
                eventId, eventType, VERSION, occurredAt.truncatedTo(ChronoUnit.MILLIS), tenantId, correlationId, payload);
    }
}
