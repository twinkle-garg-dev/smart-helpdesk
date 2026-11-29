# Notification Service — AI instructions

Java 21, Spring Boot 3. Owns the MongoDB collection `notifications`. Never calls other
services to look up users; all recipient data comes in the `notification.send` event.

## Rules
- Consume `notification.send`; a unique index on `event_id` makes processing idempotent.
- Store first (`status = pending`), then deliver, then update `status` and `sent_at`.
- Phase 1 channels: `in_app` (stored, readable via API) and `email` (logged to console
  through an `EmailSender` interface so a real provider can be plugged in later).
- API: `GET /api/v1/notifications?unread=true` and `PATCH /api/v1/notifications/{id}/read`,
  authenticated with the same Supabase JWT; filter by `user_id` and `tenant_id` from it.
- Email provider calls (Phase 2) wrapped in a circuit breaker; retried, then DLQ.

## Testing
- JUnit 5 + Testcontainers (MongoDB, Kafka). Test that a duplicate event creates only one
  notification.
