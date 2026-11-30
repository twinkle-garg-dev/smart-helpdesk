import { renderToStaticMarkup } from "react-dom/server";
import { describe, expect, it } from "vitest";
import { StatusBadge } from "@/components/StatusBadge";
import { StatusFilter } from "@/components/StatusFilter";
import { TicketList } from "@/components/TicketList";
import { TICKET_STATUSES, type Ticket } from "@/lib/api/types";

function ticket(overrides: Partial<Ticket> = {}): Ticket {
  return {
    id: "3f2c1d9e-8a47-4b6a-9c21-0e5d7a1b2c3d",
    title: "Payment failed",
    description: "Money was deducted but no order",
    status: "open",
    priority: null,
    created_at: "2026-11-30T10:15:30Z",
    updated_at: "2026-11-30T10:15:30Z",
    resolved_at: null,
    ...overrides,
  };
}

describe("StatusBadge", () => {
  it("shows the customer-friendly label, not the internal name", () => {
    const html = renderToStaticMarkup(<StatusBadge status="ai_processing" />);

    expect(html).toContain("Being reviewed");
    expect(html).not.toContain("ai_processing");
  });
});

describe("TicketList", () => {
  it("links each ticket to its page and shows its status and date", () => {
    const html = renderToStaticMarkup(<TicketList tenant="shopkart" tickets={[ticket()]} />);

    expect(html).toContain('href="/shopkart/tickets/3f2c1d9e-8a47-4b6a-9c21-0e5d7a1b2c3d"');
    expect(html).toContain("Payment failed");
    expect(html).toContain("Received");
    expect(html).toContain("30 Nov 2026, 10:15 UTC");
  });

  it("shows a friendly message when there are no tickets", () => {
    const html = renderToStaticMarkup(<TicketList tenant="shopkart" tickets={[]} />);

    expect(html).toContain("You have not raised any tickets yet.");
  });

  it("names the status in the empty message when a filter is active", () => {
    const html = renderToStaticMarkup(<TicketList tenant="shopkart" tickets={[]} statusFilter="resolved" />);

    expect(html).toContain("Resolved");
    expect(html).not.toContain("not raised any tickets");
  });

  it("shows HTML in a ticket title as plain text (no injection)", () => {
    const title = '<img src=x onerror="alert(1)"><script>alert(2)</script>';

    const html = renderToStaticMarkup(<TicketList tenant="shopkart" tickets={[ticket({ title })]} />);

    expect(html).not.toContain("<img");
    expect(html).not.toContain("<script");
    expect(html).toContain("&lt;img");
    expect(html).toContain("&lt;script&gt;");
  });

  it("never renders the description or fields the customer must not see", () => {
    const extra = { ai_summary: "secret summary", ai_suggested_reply: "secret reply" } as unknown as Partial<Ticket>;

    const html = renderToStaticMarkup(<TicketList tenant="shopkart" tickets={[ticket(extra)]} />);

    expect(html).not.toContain("secret");
  });
});

describe("StatusFilter", () => {
  it("offers All and every status, with the current one selected", () => {
    const html = renderToStaticMarkup(<StatusFilter current="resolved" />);

    expect(html).toContain('<option value="">All</option>');
    for (const status of TICKET_STATUSES) {
      expect(html).toContain(`value="${status}"`);
    }
    expect(html).toMatch(/<option value="resolved" selected="">/);
  });

  it("is a GET form with no cursor field, so changing the filter starts from the newest tickets", () => {
    const html = renderToStaticMarkup(<StatusFilter />);

    expect(html).toContain('method="get"');
    expect(html).not.toContain('name="cursor"');
  });
});
