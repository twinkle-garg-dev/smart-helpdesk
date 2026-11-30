import { TICKET_STATUSES, type TicketStatus } from "@/lib/api/types";
import { tenantPath } from "@/lib/tenant";

/** How each status is worded for a customer. Internal names (ai_processing, escalated) are not shown as-is. */
export const STATUS_LABELS: Record<TicketStatus, string> = {
  open: "Received",
  ai_processing: "Being reviewed",
  auto_resolved: "Answered automatically",
  assigned: "With our team",
  in_progress: "In progress",
  resolved: "Resolved",
  closed: "Closed",
  escalated: "Escalated",
};

/** Query strings can repeat a key (?a=1&a=2); Next.js then gives an array. Use the first value. */
export function firstValue(value: string | string[] | undefined): string | undefined {
  return Array.isArray(value) ? value[0] : value;
}

/** Only a known status is passed on to the backend; anything else is treated as "no filter". */
export function parseStatus(value: string | undefined): TicketStatus | undefined {
  return TICKET_STATUSES.find((status) => status === value);
}

const UUID_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

export function isUuid(value: string): boolean {
  return UUID_PATTERN.test(value);
}

/** Link to a page of the ticket list, keeping the status filter. No cursor = the newest tickets. */
export function ticketListHref(tenant: string, options: { status?: TicketStatus; cursor?: string } = {}): string {
  const query = new URLSearchParams();
  if (options.status) query.set("status", options.status);
  if (options.cursor) query.set("cursor", options.cursor);
  const queryString = query.toString();
  return `${tenantPath(tenant, "/tickets")}${queryString ? `?${queryString}` : ""}`;
}

/**
 * Dates are formatted on the server, so they are shown in UTC and say so. (A server cannot know the visitor's
 * time zone without client-side JavaScript.)
 */
export function formatDateTime(iso: string): string {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) {
    return iso;
  }
  const formatted = new Intl.DateTimeFormat("en-GB", { dateStyle: "medium", timeStyle: "short", timeZone: "UTC" }).format(date);
  return `${formatted} UTC`;
}
