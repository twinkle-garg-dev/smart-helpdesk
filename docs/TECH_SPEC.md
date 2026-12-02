# Technical Specification — Smart Helpdesk

## 1. Architecture

```
UI (Node.js + Supabase Auth)
        │  HTTPS + Supabase JWT
        ▼
API Gateway / Load Balancer        (Phase 2: JWT pre-check, rate limiting)
        │
        ▼
Ticket Service (Java) ── PostgreSQL (Supabase), Redis
   │  ▲                              │
   │  │ ticket.analyzed              │ notification.send
   ▼  │                              ▼
ticket.created               Notification Service (Java) ── MongoDB
   │  │                              │
   ▼  │                              ▼
AI Agent (Python) ── Qdrant      In-app / email → customer
   │
   └── LLM API (behind circuit breaker)
```

All service-to-service communication is asynchronous through Kafka, except one internal
read API (AI Agent → Ticket Service, customer ticket history).

## 2. Services and data ownership

| Service | Language | Owns | Responsibility |
|---|---|---|---|
| Ticket Service | Java 21, Spring Boot 3 | PostgreSQL tables in DATABASE_SCHEMA.md | Tickets, teams, categories, roles, routing, assignment, outbox |
| AI Agent | Python 3.12, FastAPI | Qdrant `kb_articles` collection | Classification, KB search, reply drafting |
| Notification Service | Java 21, Spring Boot 3 | MongoDB `notifications` collection | Delivering and logging notifications |
| UI | Node.js | nothing (Supabase Auth only) | Screens for customers and staff |
| Supabase | managed | `auth` schema | Sign-up, login, JWT issuing |

## 3. Authentication and authorization
1. User signs up/logs in through Supabase Auth from the UI.
2. On sign-up, a DB trigger creates a `profiles` row with `user_type = 'customer'` and the
   `tenant_id` resolved from the portal's tenant slug. Staff are never created through sign-up.
3. A Supabase Custom Access Token Hook adds `tenant_id` and `user_type` claims to the JWT.
4. The UI sends the JWT as `Authorization: Bearer <token>` to Ticket Service.
5. Ticket Service verifies the JWT signature (Supabase JWKS), then reads `sub` (user id),
   `tenant_id`, `user_type`. Team role (admin/member) is looked up in `team_members`.
6. Permission rules: see the permission matrix in API_SPEC.md.

## 4. Multi-tenancy
- Shared database, `tenant_id` column on tenant-owned tables.
- Child tables (`team_members`, `ticket_messages`, `reviews`) inherit tenant via parent.
- Tenant is resolved only from the JWT. Portal URL: `/{tenant_slug}/...`.
- Qdrant searches always filter by the `tenant_id` payload field.

## 5. Ticket lifecycle

```
open ──(outbox publishes ticket.created)──> ai_processing
ai_processing ──(AI confident)──> auto_resolved
ai_processing ──(AI not confident or failed)──> assigned        (team_id set)
assigned ──(member starts work)──> in_progress                   (picked_at set)
in_progress ──(member resolves)──> resolved                      (resolved_at set)
auto_resolved | resolved ──(customer reopens)──> assigned
resolved ──(customer reviews; Phase 2: auto after 7 days)──> closed
any open state ──(Phase 2: SLA breached)──> escalated
```

Status rules:
- `assigned` means routed to a team. `assigned_to` may still be null until the team admin
  assigns a member.
- `resolved_by` = `ai` for `auto_resolved`, `human` for `resolved`.
- Only Ticket Service changes ticket status.

## 6. Routing and assignment
- Each category maps to exactly one team (`categories.team_id`).
- Every tenant must have a category named `Other`, mapped to a fallback team.
- On `ticket.analyzed` with `can_auto_resolve = true` → status `auto_resolved`, AI reply
  stored as a `ticket_messages` row with `sender_type = 'ai'`.
- Otherwise → set `category_id`, `team_id` (from the category), `priority`, AI fields,
  `sla_due_at = now() + category.sla_hours`, status `assigned`.
- If `analysis_status = failed` → route to the `Other` category's team, priority `medium`.
- Phase 1 assignment: team admin assigns manually. Phase 2: least-loaded auto-assignment
  using Redis counters.

## 7. AI Agent pipeline
1. Consume `ticket.created`.
2. Idempotency check on `event_id` (Redis key with TTL).
3. **Classify:** LLM call with the tenant's categories (names + descriptions, from the
   event payload) and the ticket text. Structured JSON output validated with Pydantic.
   Category must be one of the provided names, else treat as `Other`.
4. **Retrieve:** embed the ticket text, search Qdrant with a `tenant_id` filter, top 3.
5. **Decide:** auto-resolve only if top similarity ≥ `KB_SIMILARITY_THRESHOLD`, LLM
   `confidence` ≥ `AUTO_RESOLVE_CONFIDENCE`, and the category has
   `allow_auto_resolve = true`. Thresholds are config values tuned with the eval set.
6. **Draft reply:** LLM writes a reply grounded only in the retrieved articles.
7. Optional tool: fetch the customer's last 5 tickets from the Ticket Service internal API.
8. Publish `ticket.analyzed`.
9. On LLM failure after retries, or when the circuit is open: publish `ticket.analyzed`
   with `analysis_status = failed`. Poison messages go to `ticket.created.dlq`.

## 8. Notifications
Ticket Service publishes `notification.send` when: a ticket is created (acknowledgement),
the AI auto-resolves, staff send a public reply, or the status changes to resolved.
Notification Service stores every notification in MongoDB and delivers it (Phase 1: in-app
list + email logged to console; Phase 2: real email provider, WebSocket/SSE push).

## 9. Resilience
- Transactional outbox in Ticket Service (DECISIONS ADR-007). The relay that publishes it to Kafka polls the
  `outbox` table, retries until Kafka confirms, and survives restarts (ADR-020). Ticket creation does not wait for
  Kafka, so tickets are accepted while Kafka is down; their events are published when it returns.
- Idempotent consumers keyed on `event_id`.
- Retries with exponential backoff, then DLQ topic.
- Circuit breakers around: LLM API (AI Agent), Ticket Service internal API (AI Agent),
  email provider (Notification Service).

## 10. Local development
`docker compose up -d` starts Kafka (KRaft mode), Redis, MongoDB and Qdrant. Local Supabase is
started separately with the Supabase CLI (`supabase start`); it runs its own containers and
cannot be part of our compose file. `scripts/dev-up.ps1` runs both. Each service reads config
from environment variables; see each service's `.env.example`.

## 11. Configuration (environment variables)
| Variable | Used by |
|---|---|
| `DATABASE_URL`, `SUPABASE_JWKS_URL` | Ticket Service |
| `KAFKA_BOOTSTRAP_SERVERS` | all services |
| `REDIS_URL` | Ticket Service, AI Agent |
| `MONGO_URL` | Notification Service |
| `QDRANT_URL`, `LLM_API_KEY`, `LLM_MODEL`, `EMBEDDING_PROVIDER` | AI Agent |
| `KB_SIMILARITY_THRESHOLD`, `AUTO_RESOLVE_CONFIDENCE` | AI Agent |
| `INTERNAL_SERVICE_TOKEN` | Ticket Service, AI Agent |
