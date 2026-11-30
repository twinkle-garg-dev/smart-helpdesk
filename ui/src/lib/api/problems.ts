import { ApiError, ServiceUnavailableError } from "@/lib/api/errors";

export type Problem = {
  kind: "forbidden" | "session" | "rate-limited" | "unavailable" | "unexpected";
  title: string;
  message: string;
  /** Shown to the customer so support can find the request in the logs. */
  reference?: string;
};

export type CreateFailure = { kind: "login" } | { kind: "message"; message: string };

/**
 * What to do when POST /tickets fails: send the user to log in again (401), or show a message next to the form
 * (their text is kept). Returns null for errors that are not backend answers, so the caller rethrows.
 */
export function describeCreateFailure(error: unknown): CreateFailure | null {
  if (error instanceof ApiError && error.status === 401) {
    return { kind: "login" };
  }
  if (error instanceof ApiError && error.status === 400) {
    // The form checks the same limits first, so this is rare. The backend's own text is not shown.
    return { kind: "message", message: "Please check your title and description and try again." };
  }
  if (error instanceof ServiceUnavailableError) {
    return {
      kind: "message",
      message:
        "We could not reach the support service, so your ticket was not sent. What you wrote is still here; please try again in a moment.",
    };
  }
  const problem = describeProblem(error);
  if (!problem) {
    return null;
  }
  const reference = problem.reference ? ` (Reference for support: ${problem.reference})` : "";
  return { kind: "message", message: `${problem.message}${reference}` };
}

/**
 * Turns a failed backend call into something a customer can read. Returns null for errors it does not
 * recognise (a bug, not a backend answer), so the caller rethrows and the error page takes over.
 * 404 is not handled here: each screen decides what "not found" means for it.
 */
export function describeProblem(error: unknown): Problem | null {
  if (error instanceof ServiceUnavailableError) {
    return {
      kind: "unavailable",
      title: "The support service is not available right now",
      message: "We could not reach the service. Please wait a moment and refresh the page.",
    };
  }
  if (!(error instanceof ApiError)) {
    return null;
  }
  switch (error.status) {
    case 401:
      return {
        kind: "session",
        title: "Please log in again",
        message: "Your session is no longer valid. Log out and log in again to continue.",
      };
    case 403:
      return {
        kind: "forbidden",
        title: "This portal is for customers",
        message: "Your account is a staff account. Staff screens arrive in a later release.",
      };
    case 429:
      return {
        kind: "rate-limited",
        title: "Too many requests",
        message: error.retryAfterSeconds
          ? `Please wait ${error.retryAfterSeconds} seconds and try again.`
          : "Please wait a moment and try again.",
      };
    default:
      return {
        kind: "unexpected",
        title: "Something went wrong",
        message: "We could not complete your request. Please try again. If it keeps happening, contact support.",
        reference: error.correlationId,
      };
  }
}
