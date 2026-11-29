# Roadmap

Build in vertical slices. Finish a milestone (all acceptance criteria) before starting the next.

## Phase 1 — working system

### M0 Setup
- Monorepo, `docker-compose.yml` with Kafka (KRaft), Redis, MongoDB, Qdrant; local Supabase via CLI.
- Empty services that start and expose a health endpoint.
- Done when: infrastructure and every service start cleanly with one command each.

### M1 Ticket Service foundation
- Flyway migrations for all tables in DATABASE_SCHEMA.md; dev seed data (2 tenants:
  ShopKart and ABC College, teams, categories incl. `Other`, staff users).
- Supabase profile trigger + custom access token hook.
- JWT verification, current-user resolution, permission helper.
- `POST /tickets`, `GET /tickets`, `GET /tickets/{id}` (customer scope).
- Done when: tests prove a customer sees only their own tickets and never another tenant's.

### M2 UI basics
- Sign-up/login on `/{tenant_slug}`, create ticket, list and view tickets.

### M3 Outbox + Kafka
- Outbox relay publishes `ticket.created` and `notification.send`.
- Done when: stopping the service between DB commit and publish loses no events.

### M4 AI Agent v1 — classification only
- Consume `ticket.created`, classify, publish `ticket.analyzed`.
- Eval set of 30–50 labelled tickets; report accuracy per prompt version.

### M5 Routing in Ticket Service
- Consume `ticket.analyzed`, apply routing rules, failed-analysis fallback.

### M6 AI Agent v2 — knowledge base
- Seed KB articles into Qdrant, retrieval, auto-resolve decision, reply drafting,
  customer-history tool via the internal API.

### M7 Notification Service
- Consume `notification.send`, store in MongoDB, in-app list endpoint, console email.

### M8 Staff flows
- Team admin queue and assignment, member status changes, messages and internal notes,
  reopen, reviews. UI screens for staff.

## Phase 2 — system design practice (one at a time, measure before and after)
- API gateway with JWT pre-check and Redis rate limiting (ADR-015)
- Redis caching (tenant categories, ticket lists) with invalidation
- Circuit breakers (Resilience4j / pybreaker), retries, DLQ handling
- Horizontal scaling of the AI Agent; observe consumer lag
- Least-loaded auto-assignment with Redis counters
- SLA escalation and auto-close scheduled jobs
- Real-time updates to the UI (WebSocket or SSE)
- Load testing (k6/Locust) and bottleneck analysis
- Observability: Prometheus, Grafana, OpenTelemetry + Jaeger tracing
- Postgres read replica and query tuning with EXPLAIN ANALYZE
- Knowledge base growth from staff-approved replies
