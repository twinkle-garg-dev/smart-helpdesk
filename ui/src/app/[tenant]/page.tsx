import { redirect } from "next/navigation";
import { tenantPath } from "@/lib/tenant";

// proxy.ts normally redirects /{tenant} first (to login or tickets). This is the fallback.
export default async function TenantIndex({ params }: { params: Promise<{ tenant: string }> }) {
  const { tenant } = await params;
  redirect(tenantPath(tenant, "/tickets"));
}
