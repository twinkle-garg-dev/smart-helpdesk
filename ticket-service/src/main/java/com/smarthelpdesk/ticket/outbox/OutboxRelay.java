package com.smarthelpdesk.ticket.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * The background loop: every poll-interval, publish whatever is pending. All the logic is in
 * {@link OutboxPublisher}; this class only provides the schedule. It exists only when
 * {@code outbox.relay.enabled} is true (the default).
 *
 * {@code fixedDelay} measures from the END of one run to the start of the next, so runs never overlap, and a
 * run that has to wait for Kafka's timeout simply delays the next one.
 */
@Component
@ConditionalOnProperty(prefix = "outbox.relay", name = "enabled", havingValue = "true", matchIfMissing = true)
class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxPublisher publisher;

    OutboxRelay(OutboxPublisher publisher) {
        this.publisher = publisher;
    }

    @Scheduled(fixedDelayString = "${outbox.relay.poll-interval-ms:500}")
    void publishPending() {
        try {
            publisher.publishPending();
        } catch (RuntimeException e) {
            // Whatever goes wrong (for example the database is briefly unreachable), the loop must survive.
            log.error("Outbox relay poll failed; will try again", e);
        }
    }
}
