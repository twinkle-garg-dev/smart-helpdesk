import { redirect } from "next/navigation";
import { ApiError } from "@/lib/api/errors";
import { describeProblem } from "@/lib/api/problems";
import { getAccessToken, loadMe } from "@/lib/session";
import { tenantPath } from "@/lib/tenant";
import { ApiProblem } from "@/components/ApiProblem";
import { TicketForm } from "@/components/TicketForm";

export default async function NewTicketPage({ params }: { params: Promise<{ tenant: string }> }) {
  const { tenant } = await params;

  const accessToken = await getAccessToken();
  if (!accessToken) {
    redirect(tenantPath(tenant, "/login"));
  }

  // Only customers raise tickets. Say so up front instead of letting a staff user fill in the form and be refused.
  // The layout already loaded the profile for this request, so loadMe() reuses it (no second backend call).
  const result = await loadMe(accessToken);
  if (result.kind === "ok" && result.me.user_type === "staff") {
    const problem = describeProblem(new ApiError(403, "FORBIDDEN", "staff account"));
    if (problem) {
      return <ApiProblem problem={problem} tenant={tenant} />;
    }
  }

  return (
    <div className="mx-auto max-w-2xl">
      <h1 className="text-xl font-semibold">Raise a new ticket</h1>
      <p className="mb-6 mt-1 text-sm text-neutral-600 dark:text-neutral-400">
        Tell us what went wrong. We will confirm that we received it and keep you updated here.
      </p>
      <TicketForm tenant={tenant} />
    </div>
  );
}
