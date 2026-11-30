import { describe, expect, it } from "vitest";
import { mapSignInError, mapSignUpError } from "@/lib/auth-errors";

describe("mapSignInError", () => {
  it("explains wrong credentials", () => {
    expect(mapSignInError({ code: "invalid_credentials", message: "Invalid login credentials" })).toBe(
      "Incorrect email or password.",
    );
    expect(mapSignInError({ message: "Invalid login credentials" })).toBe("Incorrect email or password.");
  });

  it("explains an unconfirmed email", () => {
    expect(mapSignInError({ code: "email_not_confirmed", message: "Email not confirmed" })).toMatch(/confirm/i);
  });

  it("never shows raw error text for anything else", () => {
    const message = mapSignInError({ message: "connect ECONNREFUSED 127.0.0.1:54321 secret-internal" });
    expect(message).not.toContain("ECONNREFUSED");
    expect(message).not.toContain("secret-internal");
  });
});

describe("mapSignUpError", () => {
  it("explains an existing account", () => {
    expect(mapSignUpError({ code: "user_already_exists", message: "User already registered" })).toMatch(/already exists/i);
  });

  it("explains a weak password", () => {
    expect(mapSignUpError({ code: "weak_password", message: "Password should be at least 6 characters" })).toMatch(/weak/i);
  });

  it("explains an unknown portal from the sign-up trigger, without leaking the database error", () => {
    const message = mapSignUpError({ message: "Unknown or inactive tenant: nope" });
    expect(message).toMatch(/portal does not exist/i);
    expect(message).not.toContain("tenant");
    expect(mapSignUpError({ message: "Database error saving new user" })).toMatch(/portal does not exist/i);
  });

  it("explains rate limiting", () => {
    expect(mapSignUpError({ status: 429, code: "over_request_rate_limit", message: "x" })).toMatch(/too many/i);
  });

  it("falls back to a generic message", () => {
    expect(mapSignUpError({ message: "kaboom" })).toMatch(/could not create your account/i);
  });
});
