import { describe, expect, it, vi } from "vitest";
import { createApiClient } from "@/lib/api/client";
import { ApiError, ServiceUnavailableError } from "@/lib/api/errors";

const ME = {
  user_id: "u1",
  email: "riya@example.com",
  first_name: "Riya",
  last_name: null,
  user_type: "customer",
  tenant: { id: "t1", slug: "shopkart", name: "ShopKart" },
};

function json(body: unknown, init: ResponseInit = {}): Response {
  return new Response(JSON.stringify(body), { headers: { "Content-Type": "application/json" }, ...init });
}

function clientWith(fetchImpl: typeof fetch) {
  return createApiClient({ baseUrl: "http://backend:8080", fetchImpl, newCorrelationId: () => "corr-1" });
}

describe("api client requests", () => {
  it("sends the bearer token and a correlation id, and returns the parsed body", async () => {
    const fetchImpl = vi.fn(async () => json(ME));

    const me = await clientWith(fetchImpl as unknown as typeof fetch).getMe("the-token");

    expect(me).toEqual(ME);
    const [url, init] = fetchImpl.mock.calls[0] as unknown as [string, RequestInit];
    expect(url).toBe("http://backend:8080/api/v1/me");
    const headers = init.headers as Record<string, string>;
    expect(headers.Authorization).toBe("Bearer the-token");
    expect(headers["X-Correlation-Id"]).toBe("corr-1");
    expect(init.method).toBe("GET");
    expect(init.cache).toBe("no-store");
  });

  it("sends a JSON body with a content type", async () => {
    const fetchImpl = vi.fn(async () => json({ id: "x" }, { status: 201 }));

    await clientWith(fetchImpl as unknown as typeof fetch).request("/api/v1/tickets", "tok", {
      method: "POST",
      body: { title: "Hello there" },
    });

    const [, init] = fetchImpl.mock.calls[0] as unknown as [string, RequestInit];
    expect((init.headers as Record<string, string>)["Content-Type"]).toBe("application/json");
    expect(init.body).toBe('{"title":"Hello there"}');
  });

  it("returns undefined for 204 No Content", async () => {
    const fetchImpl = vi.fn(async () => new Response(null, { status: 204 }));

    await expect(clientWith(fetchImpl as unknown as typeof fetch).request("/x", "tok")).resolves.toBeUndefined();
  });
});

describe("api client errors", () => {
  async function failure(response: Response): Promise<ApiError> {
    const fetchImpl = vi.fn(async () => response);
    try {
      await clientWith(fetchImpl as unknown as typeof fetch).request("/x", "tok");
    } catch (error) {
      return error as ApiError;
    }
    throw new Error("expected the request to fail");
  }

  it.each([400, 401, 403, 404, 409])("turns a %i with an API error body into an ApiError", async (status) => {
    const error = await failure(
      json({ error: { code: "SOME_CODE", message: "Human text", correlation_id: "srv-9" } }, { status }),
    );

    expect(error).toBeInstanceOf(ApiError);
    expect(error.status).toBe(status);
    expect(error.code).toBe("SOME_CODE");
    expect(error.message).toBe("Human text");
    expect(error.correlationId).toBe("srv-9");
  });

  it("reads Retry-After on a 429", async () => {
    const error = await failure(
      json({ error: { code: "RATE_LIMITED", message: "slow down" } }, { status: 429, headers: { "Retry-After": "30" } }),
    );

    expect(error.status).toBe(429);
    expect(error.retryAfterSeconds).toBe(30);
  });

  it("ignores a Retry-After that is not a positive number", async () => {
    const error = await failure(json({}, { status: 429, headers: { "Retry-After": "soon" } }));

    expect(error.retryAfterSeconds).toBeUndefined();
  });

  it("copes with an error body that is not JSON (for example an HTML page from a proxy)", async () => {
    const error = await failure(new Response("<html>Bad gateway</html>", { status: 502, statusText: "Bad Gateway" }));

    expect(error).toBeInstanceOf(ApiError);
    expect(error.status).toBe(502);
    expect(error.code).toBe("UNKNOWN_ERROR");
    expect(error.message).toBe("Bad Gateway");
  });

  it("falls back to the correlation id header when the body has none", async () => {
    const error = await failure(json({}, { status: 500, headers: { "X-Correlation-Id": "hdr-1" } }));

    expect(error.correlationId).toBe("hdr-1");
  });

  it("reports an unreachable backend as ServiceUnavailableError", async () => {
    const fetchImpl = vi.fn(async () => {
      throw new TypeError("fetch failed");
    });

    await expect(clientWith(fetchImpl as unknown as typeof fetch).getMe("tok")).rejects.toBeInstanceOf(
      ServiceUnavailableError,
    );
  });
});

describe("api client tickets", () => {
  function calledUrl(fetchImpl: ReturnType<typeof vi.fn>): string {
    return (fetchImpl.mock.calls[0] as unknown as [string])[0];
  }

  it("lists tickets without a query string by default", async () => {
    const fetchImpl = vi.fn(async () => json({ data: [], next_cursor: null }));

    const page = await clientWith(fetchImpl as unknown as typeof fetch).listTickets("tok");

    expect(page).toEqual({ data: [], next_cursor: null });
    expect(calledUrl(fetchImpl)).toBe("http://backend:8080/api/v1/tickets");
  });

  it("passes status, cursor and limit, URL-encoded", async () => {
    const fetchImpl = vi.fn(async () => json({ data: [], next_cursor: null }));

    await clientWith(fetchImpl as unknown as typeof fetch).listTickets("tok", {
      status: "in_progress",
      cursor: "a+b/c=",
      limit: 5,
    });

    expect(calledUrl(fetchImpl)).toBe("http://backend:8080/api/v1/tickets?status=in_progress&cursor=a%2Bb%2Fc%3D&limit=5");
  });

  it("gets one ticket by id, encoding the id so it cannot change the path", async () => {
    const fetchImpl = vi.fn(async () => json({ id: "x" }));

    await clientWith(fetchImpl as unknown as typeof fetch).getTicket("tok", "../me");

    expect(calledUrl(fetchImpl)).toBe("http://backend:8080/api/v1/tickets/..%2Fme");
  });

  it("creates a ticket with a POST that sends only the title and description", async () => {
    const fetchImpl = vi.fn(async () => json({ id: "new-id", title: "Hello there" }, { status: 201 }));

    const created = await clientWith(fetchImpl as unknown as typeof fetch).createTicket("tok", {
      title: "Hello there",
      description: "A long enough description",
    });

    expect(created.id).toBe("new-id");
    const [url, init] = fetchImpl.mock.calls[0] as unknown as [string, RequestInit];
    expect(url).toBe("http://backend:8080/api/v1/tickets");
    expect(init.method).toBe("POST");
    expect(JSON.parse(init.body as string)).toEqual({ title: "Hello there", description: "A long enough description" });
  });

  it("turns TICKET_NOT_FOUND into an ApiError with the API's code", async () => {
    const fetchImpl = vi.fn(async () => json({ error: { code: "TICKET_NOT_FOUND", message: "Ticket not found" } }, { status: 404 }));

    await expect(clientWith(fetchImpl as unknown as typeof fetch).getTicket("tok", "id")).rejects.toMatchObject({
      status: 404,
      code: "TICKET_NOT_FOUND",
    });
  });
});
