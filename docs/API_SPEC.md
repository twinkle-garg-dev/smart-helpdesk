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
| GET | `/me` | Profile, user_type and team memberships |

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
