# UI — AI instructions

Node.js frontend (framework chosen in milestone M2, e.g. Next.js). The Supabase JS client
is used for authentication only.

## Rules
- Never read or write application tables through Supabase. All data comes from the Ticket
  Service and Notification Service APIs with `Authorization: Bearer <access_token>`.
- Only the Supabase anon key may appear in the UI. Never the service_role key.
- Routes are tenant-scoped: `/{tenant_slug}/login`, `/{tenant_slug}/tickets`, ...
  Pass `tenant_slug` in sign-up metadata only; the backend decides the real tenant.
- Show screens based on `user_type` from the session as a convenience only; the backend
  enforces permissions.
- Handle 401 (refresh the session or redirect to login), 404, 409, and 429 (show retry time).
- Customer screens never display AI summaries, suggested replies or internal notes.
