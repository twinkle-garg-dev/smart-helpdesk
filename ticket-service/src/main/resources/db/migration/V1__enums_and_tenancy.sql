-- Enums, tenants, profiles. Source of truth: docs/DATABASE_SCHEMA.md

CREATE TYPE user_type       AS ENUM ('customer', 'staff');
CREATE TYPE team_role       AS ENUM ('admin', 'member');
CREATE TYPE ticket_priority AS ENUM ('low', 'medium', 'high', 'urgent');
CREATE TYPE ticket_status   AS ENUM ('open', 'ai_processing', 'auto_resolved', 'assigned',
                                     'in_progress', 'resolved', 'closed', 'escalated');
CREATE TYPE resolved_by     AS ENUM ('ai', 'human');
CREATE TYPE sender_type     AS ENUM ('customer', 'staff', 'ai');

CREATE TABLE tenants (
    id         uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    name       text        NOT NULL,
    slug       text        NOT NULL UNIQUE,
    is_active  boolean     NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now()
);

-- id equals auth.users.id (ADR-010). Rows are created by the Supabase sign-up trigger.
CREATE TABLE profiles (
    id         uuid        PRIMARY KEY REFERENCES auth.users (id) ON DELETE CASCADE,
    tenant_id  uuid        NOT NULL REFERENCES tenants (id),
    email      text        NOT NULL,
    first_name text,
    last_name  text,
    address    text,
    user_type  user_type   NOT NULL DEFAULT 'customer',
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
