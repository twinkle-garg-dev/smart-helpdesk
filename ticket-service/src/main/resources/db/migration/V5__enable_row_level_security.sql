-- Enable Row Level Security on EVERY table in `public`, with no policies (ADR-018).
--
-- Why: Supabase exposes `public` tables through an automatic REST API (/rest/v1) that anyone holding
-- the public anon key can call. With RLS enabled and no policy, that API returns nothing. Ticket
-- Service connects as the `postgres` owner, which bypasses RLS, so it is unaffected; it enforces
-- tenant isolation in code (golden rule 4).
--
-- RULE FOR FUTURE MIGRATIONS: every new table must also get
--     ALTER TABLE <name> ENABLE ROW LEVEL SECURITY;
-- RlsEnabledTest fails the build if one is forgotten.

ALTER TABLE tenants           ENABLE ROW LEVEL SECURITY;
ALTER TABLE profiles          ENABLE ROW LEVEL SECURITY;
ALTER TABLE teams             ENABLE ROW LEVEL SECURITY;
ALTER TABLE team_members      ENABLE ROW LEVEL SECURITY;
ALTER TABLE categories        ENABLE ROW LEVEL SECURITY;
ALTER TABLE tickets           ENABLE ROW LEVEL SECURITY;
ALTER TABLE ticket_messages   ENABLE ROW LEVEL SECURITY;
ALTER TABLE reviews           ENABLE ROW LEVEL SECURITY;
ALTER TABLE outbox            ENABLE ROW LEVEL SECURITY;
ALTER TABLE processed_events  ENABLE ROW LEVEL SECURITY;
-- ALTER TABLE flyway_schema_history ENABLE ROW LEVEL SECURITY;

-- NOT flyway_schema_history: Flyway's own table also lives in `public`, but altering it from inside
-- a migration deadlocks (Flyway holds a lock on it through another connection while migrating).
-- It only holds migration names and checksums, no tenant data, so it is the one documented exception.
