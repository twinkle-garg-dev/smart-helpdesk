# Product Requirements — Smart Helpdesk

## 1. Problem
Companies receive many support requests (payment failures, login issues, app bugs). Over
email or phone they are hard to track, slow to answer, and many are repetitive questions
that already have documented answers.

## 2. Solution
A ticket system where every support request becomes a trackable ticket. An AI Agent reads
each ticket, classifies it, answers it from the company's knowledge base when possible, and
otherwise routes it to the right human team with a summary and a suggested reply.

## 3. Goals
- Customers get an instant acknowledgement and, for common questions, an instant answer.
- Human teams receive only tickets that need them, already classified and summarised.
- Multiple companies (tenants) use one system with fully isolated data.
- The project serves as a hands-on system design learning vehicle (see ROADMAP Phase 2).

## 4. Users
| User | Description |
|---|---|
| Customer | End user of a tenant company (e.g. a ShopKart shopper). Raises tickets. |
| Staff — team member | Tenant employee in a team. Resolves tickets assigned to them. |
| Staff — team admin | One per team. Sees the team queue and assigns tickets to members. |
| Tenant admin (later) | Configures teams and categories. Phase 1: done via seed data. |
| Platform admin (later) | Onboards tenants. Phase 1: done via seed data. |

## 5. User stories — Phase 1

### Customer
- Sign up and log in on my company's support portal.
- Create a ticket with a title and description, and get an immediate acknowledgement.
- See a list of my tickets and their status.
- Open a ticket and read the conversation (AI and staff replies, not internal notes).
- Reply to a ticket.
- Reopen an auto-resolved or resolved ticket if my problem is not solved.
- Rate a resolved ticket (1–5 stars + comment), once.
- Get notified when my ticket gets a reply or changes status.

### AI Agent (system actor)
- Classify each new ticket into one of the tenant's categories, with a priority.
- Search the tenant's knowledge base for an answer.
- If a confident answer exists, reply and mark the ticket auto-resolved.
- Otherwise route to the category's team, with a summary and a suggested reply.
- If the AI fails, route the ticket to a human anyway (never lose a ticket).

### Team admin
- See all tickets in my team's queue.
- Assign a ticket to a member of my team.
- Transfer a ticket to another team in the same tenant.
- Everything a team member can do.

### Team member
- See tickets assigned to me.
- See the AI summary, suggested reply and the customer's recent tickets.
- Reply to the customer and add internal notes.
- Move a ticket to in progress and to resolved.

## 6. Out of scope for Phase 1
- Tenant/platform admin UIs (seed data instead)
- Email-to-ticket, embeddable widget, SSO from tenant apps
- Automatic assignment, SLA escalation job, auto-close job
- Knowledge base editing UI (seed script instead)
- Attachments, rich text, multiple languages
- One user belonging to multiple tenants

## 7. Non-functional requirements
- **Isolation:** no user can ever see or change another tenant's data.
- **Reliability:** a created ticket is never lost, even if Kafka or the AI is down.
- **Responsiveness:** ticket creation responds without waiting for the AI.
- **Observability:** every request and event carries a correlation id in logs.
