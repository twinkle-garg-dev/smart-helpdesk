import Link from "next/link";
import { redirect } from "next/navigation";
import { getApiClient } from "@/lib/api/client";
import { ApiError } from "@/lib/api/errors";
import { describeProblem } from "@/lib/api/problems";
import type { TicketPage } from "@/lib/api/types";
import { getAccessToken } from "@/lib/session";
import { firstValue, parseStatus, ticketListHref } from "@/lib/tickets";
import { tenantPath } from "@/lib/tenant";
import { ApiProblem } from "@/components/ApiProblem";
import { StatusFilter } from "@/components/StatusFilter";
import { TicketList } from "@/components/TicketList";

type Props = {
  params: Promise<{ tenant: string }>;
  searchParams: Promise<{ status?: string | string[]; cursor?: string | string[] }>;
};

export default async function TicketsPage({ params, searchParams }: Props) {
  const { tenant } = await params;
  const query = await searchParams;
  const status = parseStatus(firstValue(query.status));
  const cursor = firstValue(query.cursor);

  const accessToken = await getAccessToken();
  if (!accessToken) {
    redirect(tenantPath(tenant, "/login")); // the session ended since the layout ran
  }

  let page: TicketPage;
  try {
    page = await getApiClient().listTickets(accessToken, { status, cursor });
  } catch (error) {
    if (error instanceof ApiError && error.code === "INVALID_CURSOR") {
      redirect(ticketListHref(tenant, { status })); // a stale or edited link: start again from the newest
    }
    const problem = describeProblem(error);
    if (!problem) {
      throw error;
    }
    return <ApiProblem problem={problem} tenant={tenant} />;
  }

  return (
    <div className="mx-auto max-w-3xl">
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-xl font-semibold">Your tickets</h1>
        <Link
          href={tenantPath(tenant, "/tickets/new")}
          className="rounded-md bg-blue-600 px-3 py-1.5 text-sm font-medium text-white hover:bg-blue-700"
        >
          New ticket
        </Link>
      </div>
      <div className="mb-4">
        <StatusFilter current={status} />
      </div>

      <TicketList tenant={tenant} tickets={page.data} statusFilter={status} />

      <nav aria-label="Ticket pages" className="mt-4 flex items-center justify-between text-sm">
        {cursor ? (
          <Link href={ticketListHref(tenant, { status })} className="text-blue-600 underline">
            ← Newest tickets
          </Link>
        ) : (
          <span />
        )}
        {page.next_cursor ? (
          <Link href={ticketListHref(tenant, { status, cursor: page.next_cursor })} className="text-blue-600 underline">
            Older tickets →
          </Link>
        ) : null}
      </nav>
    </div>
  );
}
