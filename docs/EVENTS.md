# Kafka Event Contracts

JSON Schemas live in `shared/events/`. Any change here must be mirrored there.

## Envelope (every event)
```json
{
  "event_id": "uuid",
  "event_type": "ticket.created",
  "event_version": 1,
  "occurred_at": "2026-11-27T10:15:00Z",
  "tenant_id": "uuid",
  "correlation_id": "uuid",
  "payload": { }
}
```
- Kafka message key = `ticket_id` (keeps a ticket's events ordered within a partition).
- Consumers dedupe on `event_id`.
- Breaking changes create a new `event_version`; consumers must ignore unknown fields.

## Topics
| Topic | Producer | Consumer(s) | Partitions |
|---|---|---|---|
| `ticket.created` | Ticket Service (outbox) | AI Agent | 6 |
| `ticket.analyzed` | AI Agent | Ticket Service | 6 |
| `notification.send` | Ticket Service (outbox) | Notification Service | 3 |
| `ticket.created.dlq` | AI Agent | none (manual inspection) | 1 |
| `ticket.analyzed.dlq` | Ticket Service | none | 1 |
| `notification.send.dlq` | Notification Service | none | 1 |

Topics are created by the `kafka-init` job in `docker-compose.yml` with the partition counts above
(Kafka's auto-create would make 1-partition topics, which would cap the AI Agent's parallelism).

## ticket.created (v1)
```json
{
  "ticket_id": "uuid",
  "customer_id": "uuid",
  "customer_first_name": "Riya",
  "title": "Payment deducted but order not confirmed",
  "description": "I paid ₹2000 yesterday ...",
  "categories": [
    { "name": "Payment", "description": "Payments, refunds, failed transactions", "allow_auto_resolve": true },
    { "name": "Other", "description": "Anything else", "allow_auto_resolve": false }
  ]
}
```
The tenant's active categories are included so the AI Agent never needs Ticket Service's DB.
- `categories` always contains `Other` (every tenant must have it); the schema enforces it.
- `customer_first_name` may be `null` (`profiles.first_name` is optional) and so may a category's
  `description`. A nullable field is still required: it is present with the value `null`.
- `title` and `description` are untrusted customer text: the AI Agent treats them as data.

## ticket.analyzed (v1)
```json
{
  "ticket_id": "uuid",
  "analysis_status": "success",
  "category": "Payment",
  "priority": "high",
  "confidence": 0.82,
  "can_auto_resolve": false,
  "reason": "Refund pending for 10 days, needs manual check",
  "summary": "Customer's ₹2000 payment deducted, order not created",
  "suggested_reply": "Hi Riya, ...",
  "kb_article_ids": ["uuid"],
  "model": "model-name",
  "prompt_version": "classify_v1"
}
```
- `analysis_status`: `success` | `failed`. When `failed`, only `ticket_id` and `reason`
  are required; Ticket Service routes to the `Other` category's team.
- When `can_auto_resolve` is true, `suggested_reply` is sent to the customer as an AI message.

## notification.send (v1)
```json
{
  "notification_type": "ticket_acknowledged",
  "user_id": "uuid",
  "email": "riya@example.com",
  "first_name": "Riya",
  "ticket_id": "uuid",
  "title": "We received your ticket",
  "body": "Your ticket has been registered.",
  "channels": ["in_app", "email"]
}
```
`notification_type`: `ticket_acknowledged` | `ai_replied` | `staff_replied` | `ticket_resolved`.
Recipient details travel inside the event, so Notification Service never looks up users.
`first_name` may be `null`. `channels` has at least one entry, without repeats (`in_app`, `email`).
Until M7 the only type Ticket Service produces is `ticket_acknowledged` (when a ticket is created).
