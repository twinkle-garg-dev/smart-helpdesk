import { isValidTenantSlug, tenantPath } from "@/lib/tenant";

/**
 * Optimistic redirect rules used by proxy.ts. They only improve the experience (logged-out users land on
 * the login page, logged-in users skip it). They are NOT security: the backend verifies every API call.
 * Returns the path to redirect to, or null to let the request through.
 */
export function decideRedirect(pathname: string, isAuthenticated: boolean): string | null {
  const [tenant, section] = pathname.split("/").filter(Boolean);
  if (!tenant || !isValidTenantSlug(tenant)) {
    return null;
  }

  const isAuthPage = section === "login" || section === "signup";

  if (isAuthenticated) {
    return !section || isAuthPage ? tenantPath(tenant, "/tickets") : null;
  }
  return !section || section === "tickets" ? tenantPath(tenant, "/login") : null;
}
