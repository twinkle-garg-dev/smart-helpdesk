# Database Schema

Owner: **Ticket Service** (PostgreSQL via Supabase), unless stated otherwise.
All tables use `uuid` primary keys with `DEFAULT gen_random_uuid()` and `timestamptz`
timestamps with `DEFAULT now()`. Foreign keys to users point at `profiles.id`, which equals
`auth.users.id`.

## Enums
| Enum | Values |
|---|---|
| `user_type` | `customer`, `staff` |
| `team_role` | `admin`, `member` |
| `ticket_priority` | `low`, `medium`, `high`, `urgent` |
| `ticket_status` | `open`, `ai_processing`, `auto_resolved`, `assigned`, `in_progress`, `resolved`, `closed`, `escalated` |
| `resolved_by` | `ai`, `human` |
| `sender_type` | `customer`, `staff`, `ai` |

## tenants
| Column | Type | Constraints |
|---|---|---|
| id | uuid | PK |
| name | text | NOT NULL |
| slug | text | NOT NULL, UNIQUE |
| is_active | boolean | NOT NULL DEFAULT true |
| created_at | timestamptz | NOT NULL |

## profiles
| Column | Type | Constraints |
|---|---|---|
| id | uuid | PK, FK → auth.users(id) ON DELETE CASCADE |
| tenant_id | uuid | NOT NULL, FK → tenants |
| email | text | NOT NULL, copied from auth.users at sign-up (needed for notification events) |
| first_name | text | |
| last_name | text | |
| address | text | |
| user_type | user_type | NOT NULL DEFAULT 'customer' |
| created_at, updated_at | timestamptz | NOT NULL |

## teams
| Column | Type | Constraints |
|---|---|---|
| id | uuid | PK |
| tenant_id | uuid | NOT NULL, FK → tenants |
| name | text | NOT NULL |
| is_active | boolean | NOT NULL DEFAULT true |
| created_at, updated_at | timestamptz | NOT NULL |

UNIQUE (tenant_id, name)

## team_members
| Column | Type | Constraints |
|---|---|---|
| id | uuid | PK |
| team_id | uuid | NOT NULL, FK → teams |
| user_id | uuid | NOT NULL, FK → profiles (must be `user_type = 'staff'`, enforced in service) |
| role | team_role | NOT NULL DEFAULT 'member' |
| designation | text | |
| is_active | boolean | NOT NULL DEFAULT true |
| created_at | timestamptz | NOT NULL |

UNIQUE (team_id, user_id)
`CREATE UNIQUE INDEX one_admin_per_team ON team_members (team_id) WHERE role = 'admin';`

## categories
| Column | Type | Constraints |
|---|---|---|
| id | uuid | PK |
| tenant_id | uuid | NOT NULL, FK → tenants |
| team_id | uuid | NOT NULL, FK → teams (same tenant, enforced in service) |
| name | text | NOT NULL |
| description | text | Used by the AI to understand the category |
| sla_hours | int | NOT NULL, CHECK (sla_hours > 0) |
| allow_auto_resolve | boolean | NOT NULL DEFAULT true |
| is_active | boolean | NOT NULL DEFAULT true |
| created_at | timestamptz | NOT NULL |

UNIQUE (tenant_id, name). Every tenant must have a category named `Other`.

## tickets
| Column | Type | Constraints |
|---|---|---|
| id | uuid | PK |
| tenant_id | uuid | NOT NULL, FK → tenants |
| created_by | uuid | NOT NULL, FK → profiles |
| category_id | uuid | FK → categories, nullable until analysed |
| team_id | uuid | FK → teams, nullable until routed |
| assigned_to | uuid | FK → team_members, nullable |
| title | text | NOT NULL, length 3–200 |
| description | text | NOT NULL, length 10–5000 |
| priority | ticket_priority | nullable until analysed |
| status | ticket_status | NOT NULL DEFAULT 'open' |
| ai_summary | text | Visible to staff only |
| ai_confidence | numeric(3,2) | CHECK (ai_confidence BETWEEN 0 AND 1) |
| ai_suggested_reply | text | Visible to staff only |
| resolved_by | resolved_by | |
| sla_due_at | timestamptz | |
| created_at, updated_at | timestamptz | NOT NULL |
| picked_at, resolved_at | timestamptz | |
| deleted_at | timestamptz | Soft delete |

## ticket_messages
| Column | Type | Constraints |
|---|---|---|
| id | uuid | PK |
| ticket_id | uuid | NOT NULL, FK → tickets |
| sender_type | sender_type | NOT NULL |
| sender_id | uuid | FK → profiles, NULL when sender_type = 'ai' |
| body | text | NOT NULL |
| is_internal | boolean | NOT NULL DEFAULT false (internal notes hidden from customers) |
| created_at | timestamptz | NOT NULL |

CHECK ((sender_type = 'ai') = (sender_id IS NULL))

## reviews
| Column | Type | Constraints |
|---|---|---|
| id | uuid | PK |
| ticket_id | uuid | NOT NULL, UNIQUE, FK → tickets |
| user_id | uuid | NOT NULL, FK → profiles |
| stars | smallint | NOT NULL, CHECK (stars BETWEEN 1 AND 5) |
| comment | text | |
| created_at | timestamptz | NOT NULL |

## outbox
| Column | Type | Constraints |
|---|---|---|
| id | uuid | PK (also used as the event's `event_id`) |
| aggregate_id | uuid | NOT NULL (ticket id; used as the Kafka key) |
| event_type | text | NOT NULL |
| topic | text | NOT NULL |
| payload | jsonb | NOT NULL (full event envelope) |
| created_at | timestamptz | NOT NULL |
| published_at | timestamptz | NULL until sent to Kafka |
| attempts | int | NOT NULL DEFAULT 0 |

## processed_events
| Column | Type | Constraints |
|---|---|---|
| event_id | uuid | PK |
| processed_at | timestamptz | NOT NULL |

Used by Ticket Service consumers for idempotency (insert in the same transaction as the
change; a duplicate insert means the event was already handled).

## Indexes
| Index | Purpose |
|---|---|
| tickets (tenant_id, created_by, created_at DESC) | Customer: my tickets |
| tickets (team_id, status, created_at) | Team admin: queue |
| tickets (assigned_to, status) | Member: my assigned tickets |
| tickets (status, sla_due_at) | Phase 2 SLA job |
| ticket_messages (ticket_id, created_at) | Conversation view |
| outbox (created_at) WHERE published_at IS NULL | Outbox relay polling |
| team_members (user_id) | Role lookup per request |

## Not stored on purpose
Team statistics (member counts, resolved counts, queue length, average rating) are
computed with queries. Phase 2 may add a materialized view or Redis counters.

## Supabase-managed items (Supabase CLI migrations, `supabase/migrations/`)
- Trigger on `auth.users` insert → create `profiles` row (`user_type = 'customer'`,
  `tenant_id` from `raw_user_meta_data.tenant_slug`; sign-up rejected if the slug is unknown).
- Custom Access Token Hook → add `tenant_id` and `user_type` claims from `profiles`.

## Row Level Security (Flyway migration `V5`, ADR-018)
- RLS is enabled on **every** table in `public`, with **no policies**. The one exception is
  Flyway's own `flyway_schema_history` (migration names and checksums only, no tenant data): it
  cannot be altered from inside a migration because Flyway holds a lock on it. Supabase's REST API (`/rest/v1`) therefore returns nothing to anyone using the anon
  key. Ticket Service connects as `postgres`, which bypasses RLS, and enforces tenant isolation in code.
- It lives in Flyway, not in `supabase/migrations/`: Supabase migrations run before Flyway, when the
  tables do not exist yet.
- Every new table needs `ALTER TABLE ... ENABLE ROW LEVEL SECURITY` in its migration;
  `RlsEnabledTest` fails the build otherwise.

## Other services' stores

### AI Agent — Qdrant collection `kb_articles`
Vector: embedding of `title + body`. Payload: `article_id`, `tenant_id`, `category`,
`title`, `body`, `created_at`. Every search filters by `tenant_id`.

### Notification Service — MongoDB collection `notifications`
```
{ _id, event_id (unique index), tenant_id, user_id, channel: "in_app" | "email",
  type, title, body, ticket_id, status: "pending" | "sent" | "failed",
  read_at, created_at, sent_at }
```
