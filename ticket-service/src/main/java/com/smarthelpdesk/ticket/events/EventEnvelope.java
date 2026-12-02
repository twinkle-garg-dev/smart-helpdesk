package com.smarthelpdesk.ticket.events;

import java.time.Instant;
import java.util.UUID;

/**
 * The wrapper around every event (shared/events/envelope.v1.json, docs/EVENTS.md). Serialised to JSON by
 * {@link EventJson}; the field names there are snake_case (event_id, occurred_at, ...).
 *
 * @param eventId       unique per event; equals the outbox row id. Consumers deduplicate on it (golden rule 7).
 * @param correlationId the id of the request that caused the event
 */
public record EventEnvelope<T>(
        UUID eventId,
        String eventType,
        int eventVersion,
        Instant occurredAt,
        UUID tenantId,
        UUID correlationId,
        T payload) {
}
