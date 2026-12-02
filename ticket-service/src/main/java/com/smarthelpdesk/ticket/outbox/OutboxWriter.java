package com.smarthelpdesk.ticket.outbox;

import com.smarthelpdesk.ticket.events.EventEnvelope;
import com.smarthelpdesk.ticket.events.EventJson;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records an event in the outbox. It must be called from inside the transaction of the business change it
 * belongs to (golden rule 6): {@code MANDATORY} makes Spring throw if there is no transaction, so a caller
 * cannot accidentally write an event that could outlive, or be lost without, its ticket.
 * It never touches Kafka: publishing is the relay's job, in its own transaction.
 */
@Component
public class OutboxWriter {

    private final OutboxRepository outbox;

    public OutboxWriter(OutboxRepository outbox) {
        this.outbox = outbox;
    }

    /**
     * @param aggregateId the ticket the event is about; it becomes the Kafka message key, so all events of
     *                    one ticket stay in order within a partition
     * @param topic       where the relay will publish it
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void write(UUID aggregateId, String topic, EventEnvelope<?> event) {
        // The outbox row id IS the event_id, so a consumer's duplicate check and this row are the same key.
        outbox.save(OutboxEvent.pending(event.eventId(), aggregateId, event.eventType(), topic, EventJson.toJson(event)));
    }
}
