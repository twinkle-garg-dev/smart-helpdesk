import { describe, expect, it } from "vitest";
import { isValidTenantSlug, tenantPath } from "@/lib/tenant";

describe("isValidTenantSlug", () => {
  it.each(["shopkart", "abc-college", "a1", "school-2026", "x".repeat(63)])("accepts %s", (slug) => {
    expect(isValidTenantSlug(slug)).toBe(true);
  });

  it.each([
    ["empty", ""],
    ["one character", "a"],
    ["upper case", "ShopKart"],
    ["underscore", "shop_kart"],
    ["leading hyphen", "-shop"],
    ["trailing hyphen", "shop-"],
    ["double hyphen", "shop--kart"],
    ["spaces", "shop kart"],
    ["path traversal", "../etc"],
    ["encoded slash", "a%2Fb"],
    ["dot", "shop.kart"],
    ["too long", "x".repeat(64)],
    ["reserved: api", "api"],
    ["reserved: _next", "_next"],
  ])("rejects %s", (_label, slug) => {
    expect(isValidTenantSlug(slug)).toBe(false);
  });
});

describe("tenantPath", () => {
  it("builds portal paths", () => {
    expect(tenantPath("shopkart")).toBe("/shopkart");
    expect(tenantPath("shopkart", "/tickets")).toBe("/shopkart/tickets");
  });
});
