import { describe, expect, it } from "vitest";
import {
  NAME_MAX_LENGTH,
  PASSWORD_MIN_LENGTH,
  TICKET_DESCRIPTION_MAX,
  TICKET_DESCRIPTION_MIN,
  TICKET_TITLE_MAX,
  TICKET_TITLE_MIN,
  validateLogin,
  validateSignup,
  validateTicket,
} from "@/lib/validation";

const validSignup = { email: "riya@example.com", password: "secret1", firstName: "Riya", lastName: "Sharma" };

describe("validateLogin", () => {
  it("accepts an email and a password", () => {
    expect(validateLogin({ email: "riya@example.com", password: "x" })).toEqual({});
  });

  it.each(["", "riya", "riya@", "@example.com", "riya @example.com", "riya@example"])("rejects email %j", (email) => {
    expect(validateLogin({ email, password: "x" }).email).toBeDefined();
  });

  it("requires a password", () => {
    expect(validateLogin({ email: "riya@example.com", password: "" }).password).toBeDefined();
  });
});

describe("validateSignup", () => {
  it("accepts valid input", () => {
    expect(validateSignup(validSignup)).toEqual({});
  });

  it("allows an empty last name", () => {
    expect(validateSignup({ ...validSignup, lastName: "" })).toEqual({});
  });

  it("enforces the password minimum, exactly at the boundary", () => {
    expect(validateSignup({ ...validSignup, password: "a".repeat(PASSWORD_MIN_LENGTH - 1) }).password).toBeDefined();
    expect(validateSignup({ ...validSignup, password: "a".repeat(PASSWORD_MIN_LENGTH) }).password).toBeUndefined();
  });

  it("requires a first name and limits name lengths", () => {
    expect(validateSignup({ ...validSignup, firstName: "" }).firstName).toBeDefined();
    expect(validateSignup({ ...validSignup, firstName: "a".repeat(NAME_MAX_LENGTH + 1) }).firstName).toBeDefined();
    expect(validateSignup({ ...validSignup, lastName: "a".repeat(NAME_MAX_LENGTH + 1) }).lastName).toBeDefined();
    expect(validateSignup({ ...validSignup, firstName: "a".repeat(NAME_MAX_LENGTH) }).firstName).toBeUndefined();
  });

  it("reports every problem at once", () => {
    const errors = validateSignup({ email: "nope", password: "1", firstName: "", lastName: "" });
    expect(Object.keys(errors).sort()).toEqual(["email", "firstName", "password"]);
  });
});

describe("validateTicket", () => {
  const description = "d".repeat(TICKET_DESCRIPTION_MIN);

  it("accepts the shortest and the longest allowed values", () => {
    expect(validateTicket({ title: "t".repeat(TICKET_TITLE_MIN), description })).toEqual({});
    expect(
      validateTicket({ title: "t".repeat(TICKET_TITLE_MAX), description: "d".repeat(TICKET_DESCRIPTION_MAX) }),
    ).toEqual({});
  });

  it("rejects a title that is too short or too long, exactly at the boundaries", () => {
    expect(validateTicket({ title: "t".repeat(TICKET_TITLE_MIN - 1), description }).title).toBeDefined();
    expect(validateTicket({ title: "t".repeat(TICKET_TITLE_MAX + 1), description }).title).toContain("201");
  });

  it("rejects a description that is too short or too long, exactly at the boundaries", () => {
    expect(validateTicket({ title: "A title", description: "d".repeat(TICKET_DESCRIPTION_MIN - 1) }).description).toBeDefined();
    expect(validateTicket({ title: "A title", description: "d".repeat(TICKET_DESCRIPTION_MAX + 1) }).description).toContain("5001");
  });

  it("treats empty values as too short and reports both fields at once", () => {
    expect(Object.keys(validateTicket({ title: "", description: "" })).sort()).toEqual(["description", "title"]);
  });
});
