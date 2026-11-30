# Architecture Decision Records

Each entry: context → decision → consequence. Add a new entry instead of editing an old one.

**ADR-001 Microservices.** Three backend services (Ticket, AI Agent, Notification) + UI,
to practise service boundaries and async communication. Cost: more operational complexity.

**ADR-002 Kafka for async messaging.** Durable, replayable, partitioned; lets the AI Agent
scale with consumer groups. Max parallel AI consumers = partition count.

**ADR-003 Database per service.** Ticket Service: PostgreSQL. AI Agent: Qdrant.
Notification Service: MongoDB (flexible notification shapes). No cross-service DB access.

**ADR-004 Supabase for authentication.** Managed sign-up/login and JWTs. The backend
verifies JWTs itself and owns all authorization for ticket data.

**ADR-005 Multi-tenancy with a shared database + tenant_id.** Simplest and cheapest. Risks:
noisy neighbour and isolation bugs; mitigated by mandatory tenant filters and tests.

**ADR-006 Roles.** `profiles.user_type` = `customer` | `staff`. Team-level role in
`team_members.role` = `admin` | `member`. Sign-up always creates customers.

**ADR-007 Transactional outbox.** Ticket Service writes events to an `outbox` table in
the same transaction as the business change; a relay publishes to Kafka. Avoids the
dual-write problem. Consequence: at-least-once delivery, so consumers must be idempotent.

**ADR-008 Python for the AI Agent.** Best ecosystem for LLM, embeddings and vector DB clients.

**ADR-009 Qdrant for knowledge base vectors.** Keeps AI data separate from Ticket
Service's database (ADR-003). Alternative considered: pgvector.

**ADR-010 Foreign keys reference profiles, not auth.users.** Same id; gives direct joins
to name, email and tenant.

**ADR-011 Categories as a table, not an enum.** Categories differ per tenant and must be
configurable without migrations.

**ADR-012 Derived statistics are not stored.** Team stats are computed by queries;
denormalise later only if measured performance requires it.

**ADR-013 User data in other services via JWT and event payloads.** No service queries
user data from another service's DB.

**ADR-014 Migrations.** Ticket tables via Flyway in Ticket Service. Supabase auth items
(trigger, token hook, RLS) via Supabase CLI migrations.

**ADR-015 Rate limiting (Phase 2).** Redis, rolling window, keyed by tenant/user id (not
the raw API key), atomic Lua INCR + EXPIRE; 429 with `Retry-After` and `X-RateLimit-*`.

**ADR-016 Single tenant per user (Phase 1).** Email is unique in `auth.users`. A
`user_tenants` table is the future path for users who belong to several tenants.

**ADR-017 Email copied into profiles.** Ticket Service needs the customer's email to put
in `notification.send` events. Copied once at sign-up by the profile trigger.

**ADR-018 RLS on every table, no policies, in Flyway.** Context: Supabase exposes `public`
tables through an automatic REST API callable with the public anon key; tested locally, it
returned `profiles`, `tenants` and `teams` rows. The UI never reads tables (golden rule 2), so
that path is not needed. Decision: enable RLS on all `public` tables with no policies (deny by
default); Ticket Service connects as `postgres`, bypasses RLS, and enforces `tenant_id` in code.
Done in Flyway `V5` rather than a Supabase CLI migration, because Supabase migrations run before
Flyway and the tables do not exist yet. `RlsEnabledTest` fails if a new table lacks RLS.
Exception: `flyway_schema_history` (no tenant data; a migration cannot alter it, Flyway holds a lock).
Alternative considered: removing `public` from `api.schemas` (kept as an easy extra layer).
Consequence: if the UI ever needs direct reads, add narrow policies explicitly.

**ADR-019 UI: Next.js, backend calls from the Next.js server.** Context: M2 needs login, sign-up and ticket
screens on `/{tenant_slug}`. Decision: Next.js (App Router) with Tailwind. Supabase auth runs through Server
Actions and `@supabase/ssr` cookies; pages and actions call the Ticket Service from the Next.js server with the
user's access token. The browser never calls Supabase or the Ticket Service, so no CORS is needed and the
Supabase URL, anon key and Ticket Service address are plain server env vars (no `NEXT_PUBLIC_`). Also:
`cacheComponents` / `partialPrefetching` (on by default in create-next-app 16.4) are switched off, because every
page depends on the user's cookies and there is nothing to prerender or share. `GET /me` was added to the Ticket
Service so the UI can show the tenant name and notice a user on another company's portal URL. Alternative
considered: the browser calling the Ticket Service directly (needs CORS, token in browser JavaScript).
Consequence: pages render on the server per request; a Phase 2 API gateway sits between the Next.js server and
the Ticket Service without changing the UI.
