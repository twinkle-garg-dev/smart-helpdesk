-- Teams, team members, categories.

CREATE TABLE teams (
    id         uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id  uuid        NOT NULL REFERENCES tenants (id),
    name       text        NOT NULL,
    is_active  boolean     NOT NULL DEFAULT true,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (tenant_id, name)
);

-- user_id must belong to a staff profile: enforced in the service, not in the database.
CREATE TABLE team_members (
    id          uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id     uuid        NOT NULL REFERENCES teams (id),
    user_id     uuid        NOT NULL REFERENCES profiles (id),
    role        team_role   NOT NULL DEFAULT 'member',
    designation text,
    is_active   boolean     NOT NULL DEFAULT true,
    created_at  timestamptz NOT NULL DEFAULT now(),
    UNIQUE (team_id, user_id)
);

-- At most one admin per team.
CREATE UNIQUE INDEX one_admin_per_team ON team_members (team_id) WHERE role = 'admin';

-- team_id must belong to the same tenant: enforced in the service.
-- Every tenant must have a category named 'Other' (the fallback route).
CREATE TABLE categories (
    id                 uuid        PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id          uuid        NOT NULL REFERENCES tenants (id),
    team_id            uuid        NOT NULL REFERENCES teams (id),
    name               text        NOT NULL,
    description        text,
    sla_hours          int         NOT NULL CHECK (sla_hours > 0),
    allow_auto_resolve boolean     NOT NULL DEFAULT true,
    is_active          boolean     NOT NULL DEFAULT true,
    created_at         timestamptz NOT NULL DEFAULT now(),
    UNIQUE (tenant_id, name)
);
