package com.smarthelpdesk.ticket.outbox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.Persistable;

/**
 * One row of the transactional outbox (docs/DATABASE_SCHEMA.md). It is written in the same database
 * transaction as the business change (ADR-007); a relay later publishes it to Kafka and sets published_at.
 *
 * The id is chosen by the application, not by the database, because it doubles as the event's event_id and
 * must already be known when the event is built. That is why this class implements {@link Persistable}: without
 * it Spring Data would see a non-null id, assume the row exists, and run a pointless SELECT before the INSERT.
 */
@Entity
@Table(name = "outbox")
public class OutboxEvent implements Persistable<UUID> {

    @Id
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID aggregateId;              // the ticket id; also the Kafka message key

    @Column(nullable = false, updatable = false)
    private String eventType;

    @Column(nullable = false, updatable = false)
    private String topic;

    @JdbcTypeCode(SqlTypes.JSON)           // stored as jsonb; the Java side keeps the JSON text
    @Column(nullable = false, updatable = false)
    private String payload;                // the full event envelope

    @Column(insertable = false, updatable = false)
    private Instant createdAt;             // set by the database (DEFAULT now())

    private Instant publishedAt;           // null until the relay has sent it to Kafka

    @Column(nullable = false)
    private int attempts;

    @Transient
    private boolean newEntity = true;

    protected OutboxEvent() {
        // for JPA
    }

    /** A row waiting to be published. */
    public static OutboxEvent pending(UUID eventId, UUID aggregateId, String eventType, String topic, String payload) {
        OutboxEvent event = new OutboxEvent();
        event.id = eventId;
        event.aggregateId = aggregateId;
        event.eventType = eventType;
        event.topic = topic;
        event.payload = payload;
        event.attempts = 0;
        return event;
    }

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    public boolean isNew() {
        return newEntity;
    }

    @PostPersist
    @PostLoad
    void markNotNew() {
        this.newEntity = false;
    }

    public UUID getAggregateId() {
        return aggregateId;
    }

    public String getEventType() {
        return eventType;
    }

    public String getTopic() {
        return topic;
    }

    public String getPayload() {
        return payload;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public int getAttempts() {
        return attempts;
    }
}
