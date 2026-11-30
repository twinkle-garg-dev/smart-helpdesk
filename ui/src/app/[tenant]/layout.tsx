import { notFound } from "next/navigation";
import { isValidTenantSlug } from "@/lib/tenant";
import { getAccessToken, loadMe } from "@/lib/session";
import { SessionProblem, TenantMismatch } from "@/components/SessionNotice";
import { SignOutButton } from "@/components/SignOutButton";

type Props = {
  children: React.ReactNode;
  params: Promise<{ tenant: string }>;
};

export default async function TenantLayout({ children, params }: Props) {
  const { tenant } = await params;
  if (!isValidTenantSlug(tenant)) {
    notFound();
  }

  const accessToken = await getAccessToken();
  if (!accessToken) {
    // Logged out: only the login and sign-up pages are reachable here (proxy.ts sends everything else to login).
    return (
      <>
        <header className="border-b border-neutral-200 px-6 py-3 dark:border-neutral-800">
          <span className="font-semibold">Support portal</span>{" "}
          <span className="text-sm text-neutral-500">/{tenant}</span>
        </header>
        <main className="flex-1 px-6">{children}</main>
      </>
    );
  }

  const result = await loadMe(accessToken);
  if (result.kind !== "ok") {
    return <SessionProblem kind={result.kind} tenant={tenant} />;
  }

  const { me } = result;
  // The backend decides the real tenant from the token. If the URL names another portal, say so instead of
  // showing this tenant's data under the other company's name.
  if (me.tenant.slug !== tenant) {
    return <TenantMismatch me={me} tenant={tenant} />;
  }

  const displayName = [me.first_name, me.last_name].filter(Boolean).join(" ") || me.email;
  return (
    <>
      <header className="flex items-center justify-between border-b border-neutral-200 px-6 py-3 dark:border-neutral-800">
        <span className="font-semibold">{me.tenant.name} support</span>
        <div className="flex items-center gap-4">
          <span className="text-sm text-neutral-600 dark:text-neutral-400">{displayName}</span>
          <SignOutButton tenant={tenant} />
        </div>
      </header>
      <main className="flex-1 px-6 py-8">{children}</main>
    </>
  );
}
