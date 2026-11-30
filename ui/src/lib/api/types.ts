/** GET /api/v1/me (docs/API_SPEC.md). */
export type Me = {
  user_id: string;
  email: string;
  first_name: string | null;
  last_name: string | null;
  user_type: "customer" | "staff";
  tenant: { id: string; slug: string; name: string };
};

export const TICKET_STATUSES = [
  "open",
  "ai_processing",
  "auto_resolved",
  "assigned",
  "in_progress",
  "resolved",
  "closed",
  "escalated",
] as const;

export type TicketStatus = (typeof TICKET_STATUSES)[number];

/** A ticket as a CUSTOMER sees it: no AI summary, suggested reply, team or assignee (docs/API_SPEC.md). */
export type Ticket = {
  id: string;
  title: string;
  description: string;
  status: TicketStatus;
  priority: "low" | "medium" | "high" | "urgent" | null;
  created_at: string;
  updated_at: string;
  resolved_at: string | null;
};

/** List response: next_cursor is null on the last page. */
export type TicketPage = {
  data: Ticket[];
  next_cursor: string | null;
};

/** POST /api/v1/tickets body. No tenant or user fields: identity comes from the token. */
export type CreateTicketInput = {
  title: string;
  description: string;
};

export type ListTicketsParams = {
  status?: TicketStatus;
  cursor?: string;
  limit?: number;
};
