import type { TicketStatus } from "@/lib/api/types";
import { STATUS_LABELS } from "@/lib/tickets";

const COLORS: Record<TicketStatus, string> = {
  open: "bg-blue-100 text-blue-800 dark:bg-blue-950 dark:text-blue-200",
  ai_processing: "bg-amber-100 text-amber-800 dark:bg-amber-950 dark:text-amber-200",
  auto_resolved: "bg-green-100 text-green-800 dark:bg-green-950 dark:text-green-200",
  assigned: "bg-indigo-100 text-indigo-800 dark:bg-indigo-950 dark:text-indigo-200",
  in_progress: "bg-amber-100 text-amber-800 dark:bg-amber-950 dark:text-amber-200",
  resolved: "bg-green-100 text-green-800 dark:bg-green-950 dark:text-green-200",
  closed: "bg-neutral-200 text-neutral-700 dark:bg-neutral-800 dark:text-neutral-300",
  escalated: "bg-red-100 text-red-800 dark:bg-red-950 dark:text-red-200",
};

export function StatusBadge({ status }: { status: TicketStatus }) {
  return (
    <span className={`inline-block whitespace-nowrap rounded-full px-2.5 py-0.5 text-xs font-medium ${COLORS[status]}`}>
      {STATUS_LABELS[status] ?? status}
    </span>
  );
}
