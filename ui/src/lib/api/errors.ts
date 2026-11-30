/** The Ticket Service answered with an error status. `code` is the API's error code, e.g. TICKET_NOT_FOUND. */
export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    message: string,
    readonly correlationId?: string,
    readonly retryAfterSeconds?: number,
  ) {
    super(message);
    this.name = "ApiError";
  }
}

/** The Ticket Service could not be reached (down, network error, or timed out). */
export class ServiceUnavailableError extends Error {
  constructor() {
    super("The Ticket Service is not reachable");
    this.name = "ServiceUnavailableError";
  }
}
