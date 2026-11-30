import { renderToStaticMarkup } from "react-dom/server";
import { describe, expect, it, vi } from "vitest";

// The Server Action is replaced: these tests only look at what the form renders.
vi.mock("@/lib/ticket-actions", () => ({ createTicket: vi.fn() }));

import { TicketForm } from "@/components/TicketForm";
import { TicketList } from "@/components/TicketList";

describe("TicketForm", () => {
  const html = renderToStaticMarkup(<TicketForm tenant="shopkart" />);

  /** The opening tag of the input / textarea with this name. React may write attributes in any order. */
  function field(element: "input" | "textarea", name: string): string {
    const match = html.match(new RegExp(`<${element}[^>]*name="${name}"[^>]*>`));
    if (!match) {
      throw new Error(`no <${element}> named ${name} in the form`);
    }
    return match[0];
  }

  it("has a title input and a description textarea, both labelled and required", () => {
    expect(html).toMatch(/<label[^>]*for="title"[^>]*>Title<\/label>/);
    expect(html).toMatch(/<label[^>]*for="description"[^>]*>Describe the problem<\/label>/);
    expect(field("input", "title")).toContain('required=""');
    expect(field("textarea", "description")).toContain('required=""');
  });

  it("limits the input lengths to the backend's maximums", () => {
    expect(field("input", "title")).toContain('maxLength="200"');
    expect(field("textarea", "description")).toContain('maxLength="5000"');
  });

  it("tells the customer the allowed lengths", () => {
    expect(html).toContain("3–200 characters");
    expect(html).toContain("10–5000 characters");
  });

  it("has no field for tenant or user identity", () => {
    expect(html).not.toMatch(/name="(tenant|tenant_id|user_id|created_by)"/);
  });

  it("offers a way to cancel back to the ticket list", () => {
    expect(html).toContain('href="/shopkart/tickets"');
    expect(html).toContain("Cancel");
  });

  it("has a submit button", () => {
    expect(html).toMatch(/<button[^>]*type="submit"[^>]*>Submit ticket<\/button>/);
  });
});

describe("TicketList empty state", () => {
  it("invites the customer to raise their first ticket", () => {
    const empty = renderToStaticMarkup(<TicketList tenant="shopkart" tickets={[]} />);

    expect(empty).toContain('href="/shopkart/tickets/new"');
    expect(empty).toContain("Raise your first ticket");
  });

  it("does not suggest creating one when a status filter simply matched nothing", () => {
    const filtered = renderToStaticMarkup(<TicketList tenant="shopkart" tickets={[]} statusFilter="closed" />);

    expect(filtered).not.toContain("Raise your first ticket");
  });
});
