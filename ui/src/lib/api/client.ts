import { getTicketServiceUrl } from "@/lib/config";
import { ApiError, ServiceUnavailableError } from "@/lib/api/errors";
import type { CreateTicketInput, ListTicketsParams, Me, Ticket, TicketPage } from "@/lib/api/types";

type ClientOptions = {
  baseUrl: string;
  fetchImpl?: typeof fetch;
  newCorrelationId?: () => string;
  timeoutMs?: number;
};

type RequestOptions = { method?: string; body?: unknown };

/**
 * The only place that talks to the Ticket Service. It runs on the Next.js SERVER: the browser never calls the
 * backend, so no CORS is needed and the access token is not used from browser JavaScript (ADR-019).
 */
export function createApiClient(options: ClientOptions) {
  const doFetch = options.fetchImpl ?? fetch;
  const newCorrelationId = options.newCorrelationId ?? (() => crypto.randomUUID());
  const timeoutMs = options.timeoutMs ?? 10_000;

  async function request<T>(path: string, accessToken: string, init: RequestOptions = {}): Promise<T> {
    const headers: Record<string, string> = {
      Accept: "application/json",
      Authorization: `Bearer ${accessToken}`,
      "X-Correlation-Id": newCorrelationId(),
    };
    if (init.body !== undefined) {
      headers["Content-Type"] = "application/json";
    }

    let response: Response;
    try {
      response = await doFetch(`${options.baseUrl}${path}`, {
        method: init.method ?? "GET",
        headers,
        body: init.body === undefined ? undefined : JSON.stringify(init.body),
        cache: "no-store", // every user sees their own live data, never a shared cached copy
        signal: AbortSignal.timeout(timeoutMs),
      });
    } catch {
      throw new ServiceUnavailableError();
    }

    if (!response.ok) {
      throw await toApiError(response);
    }
    if (response.status === 204) {
      return undefined as T;
    }
    return (await response.json()) as T;
  }

  return {
    request,
    getMe: (accessToken: string) => request<Me>("/api/v1/me", accessToken),

    /** The caller's own tickets, newest first. `cursor` is the opaque next_cursor of the previous page. */
    listTickets: (accessToken: string, params: ListTicketsParams = {}) => {
      const query = new URLSearchParams();
      if (params.status) query.set("status", params.status);
      if (params.cursor) query.set("cursor", params.cursor);
      if (params.limit) query.set("limit", String(params.limit));
      const queryString = query.toString();
      return request<TicketPage>(`/api/v1/tickets${queryString ? `?${queryString}` : ""}`, accessToken);
    },

    getTicket: (accessToken: string, id: string) =>
      request<Ticket>(`/api/v1/tickets/${encodeURIComponent(id)}`, accessToken),

    createTicket: (accessToken: string, input: CreateTicketInput) =>
      request<Ticket>("/api/v1/tickets", accessToken, { method: "POST", body: input }),
  };
}

/** Reads the {"error": {code, message, correlation_id}} body; tolerates anything else (HTML from a proxy, empty). */
async function toApiError(response: Response): Promise<ApiError> {
  let code = "UNKNOWN_ERROR";
  let message = response.statusText || "Request failed";
  let correlationId = response.headers.get("X-Correlation-Id") ?? undefined;
  try {
    const body = await response.json();
    if (body?.error) {
      code = body.error.code ?? code;
      message = body.error.message ?? message;
      correlationId = body.error.correlation_id ?? correlationId;
    }
  } catch {
    // body was not JSON: keep the defaults
  }
  const retryAfter = Number(response.headers.get("Retry-After"));
  return new ApiError(
    response.status,
    code,
    message,
    correlationId,
    Number.isFinite(retryAfter) && retryAfter > 0 ? retryAfter : undefined,
  );
}

let shared: ReturnType<typeof createApiClient> | undefined;

/** The client wired to TICKET_SERVICE_URL. */
export function getApiClient() {
  shared ??= createApiClient({ baseUrl: getTicketServiceUrl() });
  return shared;
}
