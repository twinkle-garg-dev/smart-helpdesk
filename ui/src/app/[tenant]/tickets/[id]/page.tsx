import Link from "next/link";
import { notFound, redirect } from "next/navigation";
import { getApiClient } from "@/lib/api/client";
import { ApiError } from "@/lib/api/errors";
import { describeProblem } from "@/lib/api/problems";
import type { Ticket } from "@/lib/api/types";
import { getAccessToken } from "@/lib/session";
import { firstValue, formatDateTime, isUuid, ticketListHref } from "@/lib/tickets";
import { tenantPath } from "@/lib/tenant";
import { ApiProblem } from "@/components/ApiProblem";
import { StatusBadge } from "@/components/StatusBadge";

type Props = {
  params: Promise<{ tenant: string; id: string }>;
  searchParams: Promise<{ created?: string | string[] }>;
};

export default async function TicketPage({ params, searchParams }: Props) {
  const { tenant, id } = await params;
  const justCreated = firstValue((await searchParams).created) === "1"; // set by the create-ticket action
  if (!isUuid(id)) {
    notFound(); // no point asking the backend about something that cannot be a ticket id
  }

  const accessToken = await getAccessToken();
  if (!accessToken) {
    redirect(tenantPath(tenant, "/login"));
  }

  let ticket: Ticket;
  try {
    ticket = await getApiClient().getTicket(accessToken, id);
  } catch (error) {
    // The backend answers 404 both for a missing ticket and for someone else's ticket. Same screen for both.
    if (error instanceof ApiError && (error.status === 404 || error.status === 400)) {
      notFound();
    }
    const problem = describeProblem(error);
    if (!problem) {
      throw error;
    }
    return <ApiProblem problem={problem} tenant={tenant} />;
  }

  return (
    <article className="mx-auto max-w-3xl">
      {justCreated ? (
        <p
          role="status"
          className="mb-4 rounded-md bg-green-50 px-4 py-3 text-sm text-green-900 dark:bg-green-950 dark:text-green-200"
        >
          Thank you, we have received your ticket. The status below will update as we work on it.
        </p>
      ) : null}

      <Link href={ticketListHref(tenant)} className="text-sm text-blue-600 underline">
        ← Your tickets
      </Link>

      <header className="mt-4 flex items-start justify-between gap-4">
        <h1 className="text-xl font-semibold">{ticket.title}</h1>
        <StatusBadge status={ticket.status} />
      </header>

      <dl className="mt-3 flex flex-wrap gap-x-6 gap-y-1 text-sm text-neutral-500">
        <div>
          <dt className="inline">Raised </dt>
          <dd className="inline">{formatDateTime(ticket.created_at)}</dd>
        </div>
        <div>
          <dt className="inline">Last updated </dt>
          <dd className="inline">{formatDateTime(ticket.updated_at)}</dd>
        </div>
        {ticket.resolved_at ? (
          <div>
            <dt className="inline">Resolved </dt>
            <dd className="inline">{formatDateTime(ticket.resolved_at)}</dd>
          </div>
        ) : null}
      </dl>

      {/* whitespace-pre-wrap keeps the customer's line breaks; React escapes the text itself */}
      <p className="mt-6 whitespace-pre-wrap break-words rounded-md border border-neutral-200 p-4 dark:border-neutral-800">
        {ticket.description}
      </p>
    </article>
  );
}
