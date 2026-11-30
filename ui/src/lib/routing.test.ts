import { describe, expect, it } from "vitest";
import { decideRedirect } from "@/lib/routing";

describe("decideRedirect when logged out", () => {
  it.each([
    ["/shopkart", "/shopkart/login"],
    ["/shopkart/", "/shopkart/login"],
    ["/shopkart/tickets", "/shopkart/login"],
    ["/shopkart/tickets/new", "/shopkart/login"],
    ["/shopkart/tickets/3f1c", "/shopkart/login"],
  ])("sends %s to %s", (path, expected) => {
    expect(decideRedirect(path, false)).toBe(expected);
  });

  it.each(["/shopkart/login", "/shopkart/signup", "/"])("lets %s through", (path) => {
    expect(decideRedirect(path, false)).toBeNull();
  });
});

describe("decideRedirect when logged in", () => {
  it.each([
    ["/shopkart", "/shopkart/tickets"],
    ["/shopkart/login", "/shopkart/tickets"],
    ["/shopkart/signup", "/shopkart/tickets"],
  ])("sends %s to %s", (path, expected) => {
    expect(decideRedirect(path, true)).toBe(expected);
  });

  it.each(["/shopkart/tickets", "/shopkart/tickets/new", "/"])("lets %s through", (path) => {
    expect(decideRedirect(path, true)).toBeNull();
  });
});

describe("decideRedirect ignores paths that are not tenant portals", () => {
  it.each(["/api/health", "/_next/static/x.js", "/Not_A_Slug/tickets", "/a/tickets"])("%s", (path) => {
    expect(decideRedirect(path, false)).toBeNull();
    expect(decideRedirect(path, true)).toBeNull();
  });
});
