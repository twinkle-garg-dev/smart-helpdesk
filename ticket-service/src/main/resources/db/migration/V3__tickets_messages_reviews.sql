-- Tickets, ticket messages, reviews.

CREATE TABLE tickets (
    id                 uuid            PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id          uuid            NOT NULL REFERENCES tenants (id),
    created_by         uuid            NOT NULL REFERENCES profiles (id),
    category_id        uuid            REFERENCES categories (id),   -- null until analysed
    team_id            uuid            REFERENCES teams (id),        -- null until routed
    assigned_to        uuid            REFERENCES team_members (id),
    title              text            NOT NULL CHECK (char_length(title) BETWEEN 3 AND 200),
    description        text            NOT NULL CHECK (char_length(description) BETWEEN 10 AND 5000),
    priority           ticket_priority,                              -- null until analysed
    status             ticket_status   NOT NULL DEFAULT 'open',
    ai_summary         text,                                         -- staff only
    ai_confidence      numeric(3, 2)   CHECK (ai_confidence BETWEEN 0 AND 1),
    ai_suggested_reply text,                                         -- staff only
    resolved_by        resolved_by,
    sla_due_at         timestamptz,
    created_at         timestamptz     NOT NULL DEFAULT now(),
    updated_at         timestamptz     NOT NULL DEFAULT now(),
    picked_at          timestamptz,
    resolved_at        timestamptz,
    deleted_at         timestamptz                                   -- soft delete
);

-- tenant_id is not repeated here: a message inherits the tenant of its ticket.
CREATE TABLE ticket_messages (
    id          uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_id   uuid        NOT NULL REFERENCES tickets (id),
    sender_type sender_type NOT NULL,
    sender_id   uuid        REFERENCES profiles (id),
    body        text        NOT NULL,
    is_internal boolean     NOT NULL DEFAULT false,                  -- internal notes hidden from customers
    created_at  timestamptz NOT NULL DEFAULT now(),
    CHECK ((sender_type = 'ai') = (sender_id IS NULL))
);

CREATE TABLE reviews (
    id         uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_id  uuid        NOT NULL UNIQUE REFERENCES tickets (id),  -- one review per ticket
    user_id    uuid        NOT NULL REFERENCES profiles (id),
    stars      smallint    NOT NULL CHECK (stars BETWEEN 1 AND 5),
    comment    text,
    created_at timestamptz NOT NULL DEFAULT now()
);
