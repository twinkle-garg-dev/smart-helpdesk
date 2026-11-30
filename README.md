# Smart Helpdesk

Multi-tenant, AI-assisted support ticket system (learning project). Specs are in `docs/`,
build order in `docs/ROADMAP.md`, rules for AI assistants in `CLAUDE.md`.

## Prerequisites
Docker Desktop (running), Java 21 (`JAVA_HOME` must point to JDK 21), Maven, Node 20+, `uv`.
The Supabase CLI is optional: scripts fall back to `npx supabase`.

## Start / stop infrastructure
```powershell
.\scripts\dev-up.ps1      # Kafka, Redis, MongoDB, Qdrant + local Supabase
.\scripts\dev-down.ps1    # stop everything (data volumes are kept)
```
First run may need: `Set-ExecutionPolicy -Scope CurrentUser RemoteSigned`.

| Infra | Address |
|---|---|
| Kafka | localhost:9092 |
| Redis | localhost:6379 |
| MongoDB | localhost:27017 |
| Qdrant | http://localhost:6333 |
| Supabase API / Studio / mail | http://127.0.0.1:54321 / :54323 / :54324 |

`supabase start` prints the anon and service_role keys. Put them in local `.env` files only.

## Start the services (one terminal each)
| Service | Command (from its folder) | Health check |
|---|---|---|
| ticket-service | `.\mvnw.cmd spring-boot:run` | http://localhost:8080/actuator/health |
| notification-service | `.\mvnw.cmd spring-boot:run` | http://localhost:8081/actuator/health |
| ai-agent | `uv sync` once, then `uv run uvicorn ai_agent.main:app --port 8000` | http://localhost:8000/health |
| ui | `npm install` once, then `npm run dev` (needs `ui/.env.local`, copy from `ui/.env.example`) | http://localhost:3000/api/health |

The UI portal for a company is `/{tenant_slug}`, e.g. http://localhost:3000/shopkart (needs Supabase and
ticket-service running).

Tests: `.\mvnw.cmd test` (Java), `uv run pytest` (ai-agent), `npm test` (ui).
Ticket Service tests start a PostgreSQL container, so Docker must be running.

## Database notes (Ticket Service)
- Tables are created by Flyway when Ticket Service starts. Supabase's own migrations
  (`supabase/migrations/`: sign-up trigger, token hook) are applied by `supabase start` on a fresh
  database, or with `npx supabase migration up` on an existing one.
- Sign-up only works after Ticket Service has started once (the trigger needs `tenants`/`profiles`).
- Dev seed (2 tenants, teams, categories, 12 staff) loads automatically in the `dev` profile.
  Staff login with password `password123`, e.g. `payments.admin@shopkart.test`.
- `supabase db reset` wipes the whole local database (Flyway tables too). It never runs by itself;
  `supabase stop` keeps your data.
