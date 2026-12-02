package com.smarthelpdesk.ticket.outbox;

import java.time.Clock;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * Sends pending outbox rows to Kafka (ADR-020). One call to {@link #publishPending()} is one poll.
 *
 * Guarantees, in order of importance:
 * <ol>
 *   <li><b>No loss.</b> A row is marked published only after Kafka confirmed it (acks=all). If anything goes
 *       wrong before that (Kafka down, timeout, this process killed) the row is still pending and is sent
 *       again by a later poll, even after a restart.</li>
 *   <li><b>At least once.</b> If the process dies after Kafka confirmed but before the row was marked, the event
 *       is sent a second time with the same event_id. That is why every consumer deduplicates on event_id
 *       (golden rule 7).</li>
 *   <li><b>Order.</b> Rows go oldest first, and the poll stops at the first failure, so a later row can never
 *       overtake an earlier one. The Kafka key is the ticket id, so one ticket's events stay in order within a
 *       partition.</li>
 * </ol>
 * Kafka is never called inside a database transaction: reading, sending and marking are separate steps, so a
 * slow or dead broker cannot hold a database transaction (or a connection) open.
 * Assumes ONE relay instance; scaling out would add FOR UPDATE SKIP LOCKED (Phase 2).
 */
@Component
public class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);

    private final OutboxRepository outbox;
    private final KafkaTemplate<String, String> kafka;
    private final Clock clock;
    private final OutboxProperties properties;

    public OutboxPublisher(OutboxRepository outbox, KafkaTemplate<String, String> kafka, Clock clock,
                           OutboxProperties properties) {
        this.outbox = outbox;
        this.kafka = kafka;
        this.clock = clock;
        this.properties = properties;
    }

    /** @return how many events were confirmed by Kafka and marked as published in this poll */
    public int publishPending() {
        List<OutboxEvent> pending = outbox.findUnpublished(PageRequest.of(0, properties.batchSize()));
        int published = 0;

        for (OutboxEvent event : pending) {
            try {
                // The ticket id is the key: same ticket -> same partition -> its events stay in order.
                kafka.send(event.getTopic(), event.getAggregateId().toString(), event.getPayload())
                        .get(properties.sendTimeoutMs(), TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.warn("Outbox relay interrupted while sending event {}; it stays pending", event.getId());
                break;
            } catch (ExecutionException | TimeoutException | RuntimeException e) {
                outbox.recordFailedAttempt(event.getId());
                // Only ids are logged, never the payload: it contains the customer's text and email.
                log.warn("Could not publish outbox event {} ({}) to topic {}; attempt {}; it stays pending: {}",
                        event.getId(), event.getEventType(), event.getTopic(), event.getAttempts() + 1, rootMessage(e));
                break;   // later rows must not overtake this one
            }
            outbox.markPublished(event.getId(), clock.instant());
            published++;
        }

        if (published > 0) {
            log.info("Published {} outbox event(s) to Kafka", published);
        }
        return published;
    }

    private static String rootMessage(Throwable error) {
        Throwable root = error;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        return root.getClass().getSimpleName() + ": " + root.getMessage();
    }
}
