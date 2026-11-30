import { describe, expect, it } from "vitest";
import { ApiError, ServiceUnavailableError } from "@/lib/api/errors";
import { describeCreateFailure, describeProblem } from "@/lib/api/problems";

describe("describeProblem", () => {
  it("reports an unreachable backend", () => {
    expect(describeProblem(new ServiceUnavailableError())?.kind).toBe("unavailable");
  });

  it("asks the user to log in again on 401", () => {
    expect(describeProblem(new ApiError(401, "UNAUTHORIZED", "x"))?.kind).toBe("session");
  });

  it("explains that staff accounts do not use the customer portal on 403", () => {
    const problem = describeProblem(new ApiError(403, "FORBIDDEN", "x"));

    expect(problem?.kind).toBe("forbidden");
    expect(problem?.message).toMatch(/staff/i);
  });

  it("shows the retry time on 429", () => {
    expect(describeProblem(new ApiError(429, "RATE_LIMITED", "x", undefined, 30))?.message).toContain("30 seconds");
    expect(describeProblem(new ApiError(429, "RATE_LIMITED", "x"))?.message).toMatch(/wait a moment/i);
  });

  it("gives a generic message plus a support reference for other failures, never the backend's text", () => {
    const problem = describeProblem(new ApiError(500, "INTERNAL", "stack trace: NullPointerException at X", "corr-42"));

    expect(problem?.kind).toBe("unexpected");
    expect(problem?.reference).toBe("corr-42");
    expect(problem?.message).not.toContain("NullPointerException");
  });

  it("returns null for errors that are not backend answers, so they reach the error page", () => {
    expect(describeProblem(new TypeError("boom"))).toBeNull();
    expect(describeProblem("a string")).toBeNull();
  });
});

describe("describeCreateFailure", () => {
  it("sends the user to log in again on 401", () => {
    expect(describeCreateFailure(new ApiError(401, "UNAUTHORIZED", "x"))).toEqual({ kind: "login" });
  });

  it("asks the customer to check the fields on 400, without showing the backend's text", () => {
    const failure = describeCreateFailure(new ApiError(400, "VALIDATION_ERROR", "title: size must be between 3 and 200"));

    expect(failure).toEqual({ kind: "message", message: "Please check your title and description and try again." });
  });

  it("says the ticket was not sent when the backend is unreachable, and that the text is kept", () => {
    const failure = describeCreateFailure(new ServiceUnavailableError());

    expect(failure?.kind).toBe("message");
    expect(failure && "message" in failure ? failure.message : "").toMatch(/not sent.*still here/i);
  });

  it("tells a staff user the portal is for customers on 403", () => {
    const failure = describeCreateFailure(new ApiError(403, "FORBIDDEN", "x"));

    expect(failure && "message" in failure ? failure.message : "").toMatch(/staff/i);
  });

  it("shows the retry time on 429", () => {
    const failure = describeCreateFailure(new ApiError(429, "RATE_LIMITED", "x", undefined, 12));

    expect(failure && "message" in failure ? failure.message : "").toContain("12 seconds");
  });

  it("adds the support reference for unexpected failures", () => {
    const failure = describeCreateFailure(new ApiError(500, "INTERNAL", "x", "corr-7"));

    expect(failure && "message" in failure ? failure.message : "").toContain("corr-7");
  });

  it("returns null for errors that are not backend answers", () => {
    expect(describeCreateFailure(new TypeError("boom"))).toBeNull();
  });
});
