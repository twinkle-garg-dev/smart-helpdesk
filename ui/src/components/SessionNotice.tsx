import Link from "next/link";
import type { Me } from "@/lib/api/types";
import { tenantPath } from "@/lib/tenant";
import { SignOutButton } from "@/components/SignOutButton";

function NoticeCard({ title, children }: { title: string; children: React.ReactNode }) {
  return (
    <div className="mx-auto mt-12 w-full max-w-lg rounded-lg border border-amber-300 bg-amber-50 p-6 text-amber-950 dark:border-amber-800 dark:bg-amber-950 dark:text-amber-100">
      <h1 className="text-lg font-semibold">{title}</h1>
      <div className="mt-3 space-y-4 text-sm">{children}</div>
    </div>
  );
}

/** The user is logged in to a different company's portal than the one in the URL. */
export function TenantMismatch({ me, tenant }: { me: Me; tenant: string }) {
  return (
    <NoticeCard title="This is another company's support portal">
      <p>
        You are signed in to <strong>{me.tenant.name}</strong>, but this page belongs to a different portal. Your
        tickets are only available in your own portal.
      </p>
      <div className="flex items-center gap-3">
        <Link
          href={tenantPath(me.tenant.slug, "/tickets")}
          className="rounded-md bg-blue-600 px-3 py-1.5 text-white hover:bg-blue-700"
        >
          Go to {me.tenant.name}
        </Link>
        <SignOutButton tenant={tenant} />
      </div>
    </NoticeCard>
  );
}

/** The Ticket Service could not give us the user's profile. `kind` says why. */
export function SessionProblem({
  kind,
  tenant,
}: {
  kind: "session-rejected" | "profile-missing" | "unavailable";
  tenant: string;
}) {
  if (kind === "unavailable") {
    return (
      <NoticeCard title="The support service is not available right now">
        <p>We could not reach the service. Please wait a moment and refresh the page.</p>
      </NoticeCard>
    );
  }
  return (
    <NoticeCard title="We could not verify your session">
      <p>
        {kind === "profile-missing"
          ? "Your account has no profile in this system yet."
          : "Your login was not accepted by the support service."}{" "}
        Log out and log in again. If this keeps happening, contact support.
      </p>
      <SignOutButton tenant={tenant} />
    </NoticeCard>
  );
}
