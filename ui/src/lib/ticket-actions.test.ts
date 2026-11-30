import { beforeEach, describe, expect, it, vi } from "vitest";
import { ApiError, ServiceUnavailableError } from "@/lib/api/errors";

// redirect() really works by throwing; the mock throws a readable error so tests can see where it went.
vi.mock("next/navigation", () => ({
  redirect: vi.fn((url: string) => {
    throw new Error(`REDIRECT:${url}`);
  }),
}));
vi.mock("@/lib/session", () => ({ getAccessToken: vi.fn() }));
vi.mock("@/lib/api/client", () => ({ getApiClient: vi.fn() }));

import { getApiClient } from "@/lib/api/client";
import { getAccessToken } from "@/lib/session";
import { createTicket } from "@/lib/ticket-actions";

const createTicketApi = vi.fn();

function form(title: string, description: string): FormData {
  const data = new FormData();
  data.set("title", title);
  data.set("description", description);
  return data;
}

const VALID_DESCRIPTION = "Money was deducted but no order was created";

beforeEach(() => {
  vi.clearAllMocks();
  vi.mocked(getAccessToken).mockResolvedValue("access-token");
  vi.mocked(getApiClient).mockReturnValue({ createTicket: createTicketApi } as unknown as ReturnType<typeof getApiClient>);
});

describe("createTicket action: success", () => {
  it("creates the ticket and redirects to it with the 'created' flag", async () => {
    createTicketApi.mockResolvedValue({ id: "abc-123" });

    await expect(createTicket("shopkart", {}, form("Payment failed", VALID_DESCRIPTION))).rejects.toThrow(
      "REDIRECT:/shopkart/tickets/abc-123?created=1",
    );

    expect(createTicketApi).toHaveBeenCalledTimes(1);
  });

  it("sends only the access token, the title and the description: never tenant or user ids", async () => {
    createTicketApi.mockResolvedValue({ id: "abc-123" });
    const data = form("Payment failed", VALID_DESCRIPTION);
    data.set("tenant_id", "someone-elses-tenant");
    data.set("created_by", "someone-else");

    await createTicket("shopkart", {}, data).catch(() => undefined);

    expect(createTicketApi).toHaveBeenCalledWith("access-token", {
      title: "Payment failed",
      description: VALID_DESCRIPTION,
    });
  });

  it("trims whitespace before validating and sending", async () => {
    createTicketApi.mockResolvedValue({ id: "abc-123" });

    await createTicket("shopkart", {}, form("   Login broken   ", `  ${VALID_DESCRIPTION}  `)).catch(() => undefined);

    expect(createTicketApi).toHaveBeenCalledWith("access-token", { title: "Login broken", description: VALID_DESCRIPTION });
  });
});

describe("createTicket action: validation happens before any backend call", () => {
  it.each([
    ["title too short", "ab", VALID_DESCRIPTION, "title"],
    ["title only spaces", "     ", VALID_DESCRIPTION, "title"],
    ["title too long", "t".repeat(201), VALID_DESCRIPTION, "title"],
    ["description too short", "A title", "too short", "description"],
    ["description too long", "A title", "d".repeat(5001), "description"],
  ])("%s", async (_label, title, description, field) => {
    const state = await createTicket("shopkart", {}, form(title, description));

    expect(state.fieldErrors?.[field as "title" | "description"]).toBeDefined();
    expect(createTicketApi).not.toHaveBeenCalled();
    expect(getAccessToken).not.toHaveBeenCalled();
  });

  it("keeps what the customer typed so the form can show it again", async () => {
    const state = await createTicket("shopkart", {}, form("ab", VALID_DESCRIPTION));

    expect(state.values).toEqual({ title: "ab", description: VALID_DESCRIPTION });
  });

  it("refuses a portal slug that is not valid", async () => {
    const state = await createTicket("../etc", {}, form("Payment failed", VALID_DESCRIPTION));

    expect(state.error).toMatch(/does not exist/i);
    expect(createTicketApi).not.toHaveBeenCalled();
  });
});

describe("createTicket action: failures", () => {
  it("sends a logged-out user to the login page", async () => {
    vi.mocked(getAccessToken).mockResolvedValue(null);

    await expect(createTicket("shopkart", {}, form("Payment failed", VALID_DESCRIPTION))).rejects.toThrow(
      "REDIRECT:/shopkart/login",
    );
    expect(createTicketApi).not.toHaveBeenCalled();
  });

  it("sends the user to login when the backend rejects the token (401)", async () => {
    createTicketApi.mockRejectedValue(new ApiError(401, "UNAUTHORIZED", "x"));

    await expect(createTicket("shopkart", {}, form("Payment failed", VALID_DESCRIPTION))).rejects.toThrow(
      "REDIRECT:/shopkart/login",
    );
  });

  it.each([
    ["400 validation", new ApiError(400, "VALIDATION_ERROR", "title: size must be between 3 and 200")],
    ["403 staff", new ApiError(403, "FORBIDDEN", "x")],
    ["429 rate limit", new ApiError(429, "RATE_LIMITED", "x", undefined, 20)],
    ["500 server error", new ApiError(500, "INTERNAL", "boom", "corr-9")],
    ["backend unreachable", new ServiceUnavailableError()],
  ])("shows a message and keeps the typed text on %s", async (_label, error) => {
    createTicketApi.mockRejectedValue(error);

    const state = await createTicket("shopkart", {}, form("Payment failed", VALID_DESCRIPTION));

    expect(state.error).toBeTruthy();
    expect(state.values).toEqual({ title: "Payment failed", description: VALID_DESCRIPTION });
    expect(state.error).not.toContain("size must be between"); // the backend's own text is not passed on
  });

  it("includes the support reference when the server fails", async () => {
    createTicketApi.mockRejectedValue(new ApiError(500, "INTERNAL", "boom", "corr-9"));

    const state = await createTicket("shopkart", {}, form("Payment failed", VALID_DESCRIPTION));

    expect(state.error).toContain("corr-9");
  });

  it("rethrows an error that is not a backend answer, so it reaches the error page", async () => {
    createTicketApi.mockRejectedValue(new TypeError("a bug"));

    await expect(createTicket("shopkart", {}, form("Payment failed", VALID_DESCRIPTION))).rejects.toThrow("a bug");
  });
});
