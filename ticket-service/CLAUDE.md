# Ticket Service — AI instructions

Java 21, Spring Boot 3, Maven. Owns all PostgreSQL tables in `docs/DATABASE_SCHEMA.md`.

## Structure (package by feature)
```
com.smarthelpdesk.ticket
├── config/        security, Kafka, Redis config
├── auth/          JWT verification, CurrentUser, permission checks
├── ticket/        controller, service, repository, entity, dto
├── message/       ticket messages
├── team/          teams, members, categories
├── review/
├── outbox/        OutboxEvent entity, OutboxWriter, OutboxRelay (scheduled publisher)
├── events/        Kafka consumers (ticket.analyzed) and event DTOs
└── common/        error handling, correlation id, pagination
```

## Rules
- Migrations: `src/main/resources/db/migration/V{n}__{description}.sql`. Never edit an
  applied migration. `spring.jpa.hibernate.ddl-auto=validate`.
- Dev seed data lives in a separate Flyway location enabled only in the dev profile.
- Security: Spring Security OAuth2 resource server verifying Supabase JWTs via JWKS.
  Build a `CurrentUser(userId, tenantId, userType)` from claims. Never read identity from
  request bodies.
- Every repository method on tenant-owned tables takes `tenantId` as a parameter.
- Return 404 for resources outside the caller's tenant or permission scope.
- Controllers are thin; business rules and state transitions live in services.
- State transitions are validated in one place (e.g. `TicketStateMachine`); invalid
  transitions return 409. Allowed transitions are in `docs/TECH_SPEC.md` section 5.
- Outbox: `OutboxWriter.write(...)` is called inside the same `@Transactional` method as
  the business change. `OutboxRelay` polls unpublished rows, publishes, sets `published_at`.
- Kafka consumer for `ticket.analyzed`: insert into `processed_events` in the same
  transaction as the change (duplicate = skip), commit offsets after success, failures go
  to the DLQ after retries.
- DTOs for the API; never expose entities. Customer DTOs exclude staff-only fields.
- Validation with Jakarta Bean Validation; errors in the format from `docs/API_SPEC.md`.

## Testing
- JUnit 5 + Testcontainers (PostgreSQL, Kafka).
- Required for every endpoint: happy path, unauthenticated (401), other tenant (404),
  wrong role (404 or 409 as specified).
