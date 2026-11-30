import { describe, expect, it } from "vitest";
import { TICKET_STATUSES } from "@/lib/api/types";
import { firstValue, formatDateTime, isUuid, parseStatus, STATUS_LABELS, ticketListHref } from "@/lib/tickets";

describe("STATUS_LABELS", () => {
  it("has a customer-friendly label for every status the backend can send", () => {
    for (const status of TICKET_STATUSES) {
      expect(STATUS_LABELS[status]).toBeTruthy();
      expect(STATUS_LABELS[status]).not.toContain("_"); // internal names like ai_processing are not shown
    }
  });
});

describe("parseStatus", () => {
  it.each(TICKET_STATUSES)("accepts %s", (status) => {
    expect(parseStatus(status)).toBe(status);
  });

  it.each([undefined, "", "banana", "OPEN", "open ", "open;drop", "__proto__"])("ignores %j", (value) => {
    expect(parseStatus(value)).toBeUndefined();
  });
});

describe("firstValue", () => {
  it("returns a single value, the first of several, or undefined", () => {
    expect(firstValue("a")).toBe("a");
    expect(firstValue(["a", "b"])).toBe("a");
    expect(firstValue(undefined)).toBeUndefined();
    expect(firstValue([])).toBeUndefined();
  });
});

describe("isUuid", () => {
  it("accepts UUIDs in either case", () => {
    expect(isUuid("3f2c1d9e-8a47-4b6a-9c21-0e5d7a1b2c3d")).toBe(true);
    expect(isUuid("3F2C1D9E-8A47-4B6A-9C21-0E5D7A1B2C3D")).toBe(true);
  });

  it.each(["", "abc", "3f2c1d9e8a474b6a9c210e5d7a1b2c3d", "../etc/passwd", "3f2c1d9e-8a47-4b6a-9c21-0e5d7a1b2c3d/x", "3f2c1d9e-8a47-4b6a-9c21-0e5d7a1b2c3g"])(
    "rejects %j",
    (value) => {
      expect(isUuid(value)).toBe(false);
    },
  );
});

describe("ticketListHref", () => {
  it("links to the newest tickets when there is no filter or cursor", () => {
    expect(ticketListHref("shopkart")).toBe("/shopkart/tickets");
  });

  it("keeps the status filter and adds the cursor", () => {
    expect(ticketListHref("shopkart", { status: "open" })).toBe("/shopkart/tickets?status=open");
    expect(ticketListHref("shopkart", { status: "open", cursor: "abc" })).toBe("/shopkart/tickets?status=open&cursor=abc");
  });

  it("URL-encodes the cursor", () => {
    expect(ticketListHref("shopkart", { cursor: "a b&c=d" })).toBe("/shopkart/tickets?cursor=a+b%26c%3Dd");
  });
});

describe("formatDateTime", () => {
  it("formats in UTC and says so, whatever the server's time zone", () => {
    expect(formatDateTime("2026-11-30T10:15:30Z")).toBe("30 Nov 2026, 10:15 UTC");
    expect(formatDateTime("2026-11-30T23:59:00+05:30")).toBe("30 Nov 2026, 18:29 UTC");
  });

  it("returns the original text for a value that is not a date", () => {
    expect(formatDateTime("not a date")).toBe("not a date");
  });
});
