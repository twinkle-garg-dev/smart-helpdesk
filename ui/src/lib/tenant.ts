// Portal URLs are /{tenant_slug}/... . The slug in the URL only chooses which portal to show. Which tenant a
// user really belongs to is decided by the backend from the verified JWT (golden rule 3), never by the URL.

const SLUG_PATTERN = /^[a-z0-9]+(?:-[a-z0-9]+)*$/;

// Top-level routes that must never be mistaken for a tenant slug.
const RESERVED = new Set(["api", "_next"]);

export function isValidTenantSlug(slug: string): boolean {
  return slug.length >= 2 && slug.length <= 63 && SLUG_PATTERN.test(slug) && !RESERVED.has(slug);
}

export function tenantPath(slug: string, path = ""): string {
  return `/${slug}${path}`;
}
