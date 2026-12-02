# Ticket Service REST API (v1) — DRAFT, review before implementing

Base path: `/api/v1`. All endpoints require `Authorization: Bearer <Supabase JWT>` except
`/internal/*` (service token) and health checks. `tenant_id`, `user_id`, `user_type` come
only from the JWT.

## Permission matrix
| Action | Customer | Team member | Team admin |
|---|---|---|---|
| Create ticket | yes | no | no |
| List/view tickets | own only | assigned to me | my team's tickets |
| See `ai_summary`, `ai_suggested_reply`, internal notes | no | yes | yes |
| Add public reply | own ticket | assigned ticket | team ticket |
| Add internal note | no | assigned ticket | team ticket |
| Assign to member | no | no | yes (own team's members only) |
| Change status | reopen only | assigned ticket | team ticket |
| Transfer to another team | no | no | yes (same tenant) |
| Review | own resolved ticket, once | no | no |

Access to another tenant's or another user's resource returns `404` (not `403`), so
resource existence is not leaked.

## Customer
| Method | Path | Body | Notes |
|---|---|---|---|
| POST | `/tickets` | `{ title, description }` | 201; status `open`; writes `ticket.created` + `notification.send` to the outbox in the same transaction |
| GET | `/tickets?status=&cursor=&limit=` | | Role-aware list (see matrix) |
| GET | `/tickets/{id}` | | Staff-only fields omitted for customers |
| GET | `/tickets/{id}/messages` | | Internal notes omitted for customers |
| POST | `/tickets/{id}/messages` | `{ body, is_internal? }` | `is_internal: true` rejected (400) for customers |
| POST | `/tickets/{id}/reopen` | `{ reason }` | From `auto_resolved` or `resolved` → `assigned` |
| POST | `/tickets/{id}/review` | `{ stars, comment? }` | Only when `resolved`; sets status `closed` |

### As implemented in M1 (`POST /tickets`, `GET /tickets`, `GET /tickets/{id}`)
- **Customers only.** A staff token gets `403 FORBIDDEN` on these three endpoints until the staff
  views arrive in M8.
- **`POST /tickets` body:** `{ "title": 3-200 chars, "description": 10-5000 chars }`, trimmed before
  validation. Any other field (including `tenant_id`, `created_by`, `status`) is ignored. Responds `201`
  with a `Location` header. In the SAME database transaction it writes two outbox rows: `ticket.created`
  and a `notification.send` of type `ticket_acknowledged` (carrying the request's correlation id). If the
  ticket or either event cannot be saved, nothing is saved and the response is `500`. It never waits for
  Kafka, so it works while Kafka is down. `404 PROFILE_NOT_FOUND` if the token's user and tenant have no
  matching profile.
- **Customer ticket response:** `id, title, description, status, priority, created_at, updated_at,
  resolved_at`. Never `ai_summary`, `ai_suggested_reply`, `ai_confidence`, `resolved_by`, `team_id`,
  `assigned_to`, `sla_due_at`. `priority` is null until the AI analyses the ticket.
- **`GET /tickets`:** the caller's own tickets, newest first (`created_at DESC, id DESC`), soft-deleted
  ones excluded. `status` filters by one ticket status (lower case, e.g. `open`); an unknown value is a
  `400 VALIDATION_ERROR`.
- **Pagination:** `limit` defaults to 20 and is capped at 100 (a larger value is lowered to 100);
  `limit < 1` is `400 INVALID_LIMIT`. `cursor` is the opaque `next_cursor` of the previous page; a value that
  is not a cursor is `400 INVALID_CURSOR`. `next_cursor` is `null` on the last page. A cursor never widens
  access: every page still filters by the caller's tenant and user.
- **`GET /tickets/{id}`:** another user's ticket, another tenant's ticket, a soft-deleted ticket and a
  missing ticket all return the same `404 TICKET_NOT_FOUND`. A malformed id is `400 VALIDATION_ERROR`.

## Staff
| Method | Path | Body | Notes |
|---|---|---|---|
| PATCH | `/tickets/{id}/assign` | `{ team_member_id }` | Team admin; member must be active in the ticket's team |
| PATCH | `/tickets/{id}/status` | `{ status }` | Allowed: `in_progress` (sets picked_at), `resolved` (sets resolved_at, resolved_by = human) |
| PATCH | `/tickets/{id}/transfer` | `{ team_id }` | Team admin; clears `assigned_to` |
| GET | `/teams/me` | | Teams the current staff user belongs to, with role |
| GET | `/teams/{id}/members` | | Team admin of that team |

## Reference data
| Method | Path | Notes |
|---|---|---|
| GET | `/categories` | Active categories of the caller's tenant |
| GET | `/me` | Profile, user_type and tenant. M2: `{ user_id, email, first_name, last_name, user_type, tenant: { id, slug, name } }` for customers and staff; `404 PROFILE_NOT_FOUND` if the token's user and tenant have no matching profile. Team memberships (staff) are added in M8. |

## Internal (service-to-service)
| Method | Path | Notes |
|---|---|---|
| GET | `/internal/v1/customers/{user_id}/tickets?tenant_id=&limit=5` | Used by AI Agent. Header `X-Internal-Token`. Returns title, category, status, created_at only. Not exposed through the gateway. |

## Conventions
- Pagination: cursor-based, `?cursor=<opaque>&limit=20` (max 100); response
  `{ "data": [...], "next_cursor": "..." }`.
- Errors:
  ```json
  { "error": { "code": "TICKET_NOT_FOUND", "message": "Human readable", "correlation_id": "uuid" } }
  ```
- Status codes: 400 validation, 401 bad/missing JWT, 403 the caller's role is not allowed to
  use this endpoint at all (e.g. staff calling `POST /tickets`; error code `FORBIDDEN`),
  404 resource not found, or it belongs to another tenant/user (never 403 there, so existence
  is not leaked), 409 invalid state transition, 429 rate limited (Phase 2, with `Retry-After`
  and `X-RateLimit-*` headers).
- Every response includes `X-Correlation-Id`.
- Health: `/actuator/health`.
