import Link from "next/link";
import type { Ticket, TicketStatus } from "@/lib/api/types";
import { formatDateTime, STATUS_LABELS } from "@/lib/tickets";
import { tenantPath } from "@/lib/tenant";
import { StatusBadge } from "@/components/StatusBadge";

export function TicketList({
  tenant,
  tickets,
  statusFilter,
}: {
  tenant: string;
  tickets: Ticket[];
  statusFilter?: TicketStatus;
}) {
  if (tickets.length === 0) {
    return (
      <div className="rounded-md border border-dashed border-neutral-300 px-4 py-10 text-center text-neutral-600 dark:border-neutral-700 dark:text-neutral-400">
        <p>
          {statusFilter
            ? `You have no tickets with the status “${STATUS_LABELS[statusFilter]}”.`
            : "You have not raised any tickets yet."}
        </p>
        {statusFilter ? null : (
          <Link href={tenantPath(tenant, "/tickets/new")} className="mt-3 inline-block text-blue-600 underline">
            Raise your first ticket
          </Link>
        )}
      </div>
    );
  }

  return (
    <ul className="divide-y divide-neutral-200 rounded-md border border-neutral-200 dark:divide-neutral-800 dark:border-neutral-800">
      {tickets.map((ticket) => (
        <li key={ticket.id}>
          <Link
            href={tenantPath(tenant, `/tickets/${ticket.id}`)}
            className="flex items-center justify-between gap-4 px-4 py-3 hover:bg-neutral-50 dark:hover:bg-neutral-900"
          >
            <span className="min-w-0">
              {/* React escapes text, so a title containing HTML is shown as plain text */}
              <span className="block truncate font-medium">{ticket.title}</span>
              <span className="block text-sm text-neutral-500">Raised {formatDateTime(ticket.created_at)}</span>
            </span>
            <StatusBadge status={ticket.status} />
          </Link>
        </li>
      ))}
    </ul>
  );
}
