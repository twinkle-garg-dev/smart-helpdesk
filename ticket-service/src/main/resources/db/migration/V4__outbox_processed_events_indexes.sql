-- Outbox and consumer-idempotency tables (used from M3 / M5), plus the indexes from DATABASE_SCHEMA.md.

CREATE TABLE outbox (
    id           uuid        PRIMARY KEY DEFAULT gen_random_uuid(),  -- also the event's event_id
    aggregate_id uuid        NOT NULL,                               -- ticket id; used as the Kafka key
    event_type   text        NOT NULL,
    topic        text        NOT NULL,
    payload      jsonb       NOT NULL,                               -- full event envelope
    created_at   timestamptz NOT NULL DEFAULT now(),
    published_at timestamptz,                                        -- null until sent to Kafka
    attempts     int         NOT NULL DEFAULT 0
);

CREATE TABLE processed_events (
    event_id     uuid        PRIMARY KEY,
    processed_at timestamptz NOT NULL DEFAULT now()
);

-- Customer: my tickets
CREATE INDEX idx_tickets_customer      ON tickets (tenant_id, created_by, created_at DESC);
-- Team admin: queue
CREATE INDEX idx_tickets_team_queue    ON tickets (team_id, status, created_at);
-- Member: my assigned tickets
CREATE INDEX idx_tickets_assignee      ON tickets (assigned_to, status);
-- Phase 2 SLA job
CREATE INDEX idx_tickets_sla           ON tickets (status, sla_due_at);
-- Conversation view
CREATE INDEX idx_messages_conversation ON ticket_messages (ticket_id, created_at);
-- Outbox relay polling
CREATE INDEX idx_outbox_unpublished    ON outbox (created_at) WHERE published_at IS NULL;
-- Role lookup per request
CREATE INDEX idx_team_members_user     ON team_members (user_id);
