# UI — AI instructions

Next.js 16 (App Router, TypeScript, Tailwind CSS 4). Supabase is used for authentication only. Decision and
reasons: ADR-019 in `docs/DECISIONS.md`.

**Next.js 16 differs from older versions** (for example `middleware.ts` is now `proxy.ts`, `params` is a Promise).
Check `node_modules/next/dist/docs/` before using an API from memory.

## How it works
- The browser never talks to the Ticket Service or to Supabase directly. Pages are Server Components and
  forms are Server Actions; they run on the Next.js server, which calls the Ticket Service with
  `Authorization: Bearer <access_token>`. No CORS, and the token is not used from browser JavaScript.
- Login, sign-up and logout are Server Actions in `src/lib/auth-actions.ts` using `@supabase/ssr`
  (session in cookies). `src/proxy.ts` refreshes the session on every request and redirects logged-out
  users to login (convenience only; the backend verifies every call).
- All backend calls go through `src/lib/api/client.ts`, which maps error responses to `ApiError` and an
  unreachable backend to `ServiceUnavailableError`.

## Structure
```
src/
├── proxy.ts                  session refresh + redirects (Next.js 16 "proxy", formerly middleware)
├── app/
│   ├── page.tsx              start page
│   ├── api/health/route.ts   health endpoint
│   └── [tenant]/             portal for one company: layout (header, tenant check), login, signup,
│       └── tickets/          list (filter, cursor paging), new (form), [id] (detail + not-found)
├── components/               forms, notices, ticket list / status badge / filter, small UI pieces
└── lib/
    ├── api/                  Ticket Service client, error types, response types, describeProblem()
    ├── supabase/             server client and proxy helper
    ├── auth-actions.ts       login / signup / logout Server Actions
    ├── ticket-actions.ts     create-ticket Server Action
    ├── session.ts            access token + GET /me for the current request
    └── tenant.ts, routing.ts, tickets.ts, validation.ts, auth-errors.ts
```

## Rules
- Never read or write application tables through Supabase. All data comes from the Ticket Service and
  Notification Service APIs with `Authorization: Bearer <access_token>`.
- Only the Supabase anon key may appear in the UI, and it is read on the server only. Never the
  `service_role` key. Do not give env vars a `NEXT_PUBLIC_` prefix.
- Routes are tenant-scoped: `/{tenant_slug}/login`, `/{tenant_slug}/tickets`, ... The slug in the URL only
  chooses which portal to show. Pass `tenant_slug` in sign-up metadata only; the backend decides the real
  tenant from the JWT. The tenant layout calls `GET /me` and shows a notice when the user belongs to another
  tenant than the URL.
- Show screens based on `user_type` as a convenience only; the backend enforces permissions.
- Handle 401 (the session is not accepted: ask the user to log in again), 404, 409 and 429 (show the retry
  time), and an unreachable backend.
- Customer screens never display AI summaries, suggested replies or internal notes (the API does not send them).
- Never show raw error text from Supabase or the backend; map it to a message the user can act on.
- Keep Server Actions' `redirect()` outside `try/catch` (it works by throwing).

## Commands (from `ui/`)
- `npm install` once, then `npm run dev` (http://localhost:3000). Config in `.env.local` (copy `.env.example`).
- `npm test` (Vitest), `npm run lint`, `npx tsc --noEmit`, `npm run build`.

## Testing
- Vitest for logic: API client, validation, routing rules, error mapping, tenant slugs, and the Server
  Actions (with `next/navigation`, the session and the API client mocked). Components are rendered with
  `renderToStaticMarkup` (no browser needed); remember React may write attributes in any order.
- Required: error mapping for 401/403/404/400/429 and an unreachable backend; form validation limits that
  mirror the backend's; redirect rules for logged-in and logged-out users.
