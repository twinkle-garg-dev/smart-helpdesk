package com.smarthelpdesk.ticket.outbox;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/** The outbox is not tenant-owned data: rows are internal plumbing, never exposed through the API. */
public interface OutboxRepository extends JpaRepository<OutboxEvent, UUID> {

    /**
     * Rows not yet sent, oldest first (id breaks ties between rows written in the same transaction).
     * Served by the partial index idx_outbox_unpublished.
     */
    @Query("select o from OutboxEvent o where o.publishedAt is null order by o.createdAt asc, o.id asc")
    List<OutboxEvent> findUnpublished(Pageable page);

    /** Marks a row as sent. The "is null" guard makes a second call a harmless no-op. Runs in its own transaction. */
    @Modifying
    @Transactional
    @Query("update OutboxEvent o set o.publishedAt = :at where o.id = :id and o.publishedAt is null")
    int markPublished(@Param("id") UUID id, @Param("at") Instant at);

    /** Counts a failed delivery attempt, so stuck rows can be spotted. Runs in its own transaction. */
    @Modifying
    @Transactional
    @Query("update OutboxEvent o set o.attempts = o.attempts + 1 where o.id = :id")
    int recordFailedAttempt(@Param("id") UUID id);
}
