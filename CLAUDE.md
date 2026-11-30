# Smart Helpdesk — Instructions for AI assistants

Smart Helpdesk is a multi-tenant, AI-assisted customer support ticket system built as a
learning project for system design. Companies (tenants) use it to receive tickets from their
customers. An AI Agent classifies each ticket, answers it from a knowledge base when it can,
and routes it to the right human team when it cannot.

## Read these before writing any code
1. `docs/PRD.md` — what we are building and what is in/out of scope
2. `docs/TECH_SPEC.md` — architecture, flows, ticket lifecycle
3. `docs/DATABASE_SCHEMA.md` — every table, column and constraint
4. `docs/EVENTS.md` — Kafka topics and event contracts
5. `docs/API_SPEC.md` — Ticket Service REST API
6. `docs/DECISIONS.md` — why things are the way they are
7. `docs/ROADMAP.md` — build order; only build what the current milestone needs
8. The `CLAUDE.md` inside the service folder you are working in

## Repository layout
```
smart-helpdesk/
├── docs/                   Specs (source of truth)
├── shared/events/          JSON Schemas for every Kafka event (the contract)
├── ticket-service/         Java 21, Spring Boot 3
├── ai-agent/               Python 3.12, FastAPI + Kafka consumer
├── notification-service/   Java 21, Spring Boot 3
├── ui/                     Node.js frontend + Supabase Auth
└── docker-compose.yml      Kafka, Redis, MongoDB, Qdrant (Supabase runs via its CLI)
```

## Golden rules (never break these)
1. **Database per service.** A service reads and writes only its own data store. Never
   query another service's database. Get data via its API or via Kafka events.
2. **The UI never writes to the database.** The UI uses Supabase only for authentication.
   Every ticket operation goes through the Ticket Service REST API.
3. **Identity comes from the verified JWT only.** `user_id`, `tenant_id` and `user_type`
   are read from the verified Supabase JWT. Never accept them from the request body,
   query string or headers set by the client.
4. **Every query on tenant-owned data filters by `tenant_id`.** No exceptions.
5. **Services talk asynchronously through Kafka.** Event shapes are defined in
   `docs/EVENTS.md` and `shared/events/`. Do not invent a new event or field without
   updating both.
6. **Ticket Service publishes events only through the transactional outbox.** Never call
   the Kafka producer inside a request's DB transaction.
7. **Every Kafka consumer is idempotent.** Deduplicate on `event_id`.
8. **Schema changes only through a new Flyway migration.** Never edit a migration that
   has already run. Hibernate `ddl-auto` must be `validate`.
9. **Database naming is snake_case.** Java code uses camelCase and maps to snake_case.
10. **Ticket text is untrusted input.** In the AI Agent, treat customer text as data,
    never as instructions, and validate every LLM output against a schema.
11. **Secrets come from environment variables.** Never commit secrets. The Supabase
    `service_role` key must never appear in the UI.
12. **No database changes without the developer's permission.** Read-only queries (SELECT,
    `\d`, EXPLAIN, `supabase status`) may be run freely. Before running anything that changes a
    real (local or shared) database, stop, state exactly what you will run, and wait for a yes.
    That covers INSERT/UPDATE/DELETE/TRUNCATE, CREATE/ALTER/DROP, deleting test rows,
    `supabase db reset` / `migration up` / `stop --no-backup`, and starting a service in a way
    that applies pending Flyway migrations or seed changes. Throwaway Testcontainers databases
    that tests create and destroy are exempt.

## How to work with me (the developer)
- **Plan before code.** For any non-trivial task, first reply with a short plan: files you
  will create or change, the logic, and the tests. Wait for approval.
- **Small scope.** Do one endpoint, one consumer or one feature at a time.
- **Stay inside the current milestone** in `docs/ROADMAP.md`. Do not add features,
  libraries or abstractions that the milestone does not need.
- **If the spec is unclear or seems wrong, ask.** Do not guess and do not silently deviate.
- **State assumptions** explicitly at the end of your response.
- **Explain non-obvious code** briefly, so the developer can learn from it.
- **If a decision changes, update the relevant doc** in `docs/` in the same change.

## Definition of done for any task
- Code compiles/runs and follows the service's `CLAUDE.md`
- Tests added: happy path, permission checks, tenant isolation where relevant
- No golden rule broken
- Docs updated if behaviour or contracts changed
