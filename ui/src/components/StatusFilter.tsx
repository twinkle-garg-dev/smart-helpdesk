import { TICKET_STATUSES, type TicketStatus } from "@/lib/api/types";
import { STATUS_LABELS } from "@/lib/tickets";

/**
 * A plain GET form: choosing a status and pressing Filter reloads /tickets?status=... . No client JavaScript.
 * It has no cursor field on purpose, so changing the filter always starts from the newest tickets.
 */
export function StatusFilter({ current }: { current?: TicketStatus }) {
  return (
    <form method="get" className="flex items-center gap-2">
      <label htmlFor="status" className="text-sm text-neutral-600 dark:text-neutral-400">
        Status
      </label>
      <select
        id="status"
        name="status"
        defaultValue={current ?? ""}
        className="rounded-md border border-neutral-300 bg-transparent px-2 py-1.5 text-sm dark:border-neutral-700"
      >
        <option value="">All</option>
        {TICKET_STATUSES.map((status) => (
          <option key={status} value={status}>
            {STATUS_LABELS[status]}
          </option>
        ))}
      </select>
      <button
        type="submit"
        className="rounded-md border border-neutral-300 px-3 py-1.5 text-sm hover:bg-neutral-100 dark:border-neutral-700 dark:hover:bg-neutral-900"
      >
        Filter
      </button>
    </form>
  );
}
