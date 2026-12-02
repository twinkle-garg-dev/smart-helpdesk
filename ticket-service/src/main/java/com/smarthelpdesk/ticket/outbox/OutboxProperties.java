package com.smarthelpdesk.ticket.outbox;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings of the outbox relay ({@code outbox.relay.*}).
 *
 * @param enabled       whether the scheduled relay runs at all (the publisher bean exists either way)
 * @param pollIntervalMs pause between two polls
 * @param batchSize     how many pending rows one poll sends at most
 * @param sendTimeoutMs how long to wait for Kafka to confirm a single event
 */
@ConfigurationProperties(prefix = "outbox.relay")
public record OutboxProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("500") long pollIntervalMs,
        @DefaultValue("50") int batchSize,
        @DefaultValue("10000") long sendTimeoutMs) {
}
