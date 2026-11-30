"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";

// A not-found file does not receive the route params, so the portal is read from the URL (/{tenant}/tickets/...).
export default function TicketNotFound() {
  const tenant = usePathname().split("/").filter(Boolean)[0] ?? "";
  return (
    <div className="mx-auto mt-8 max-w-lg">
      <h1 className="text-xl font-semibold">Ticket not found</h1>
      <p className="mt-3 text-neutral-600 dark:text-neutral-400">
        This ticket does not exist, or it is not one of your tickets.
      </p>
      <Link href={`/${tenant}/tickets`} className="mt-4 inline-block text-blue-600 underline">
        ← Your tickets
      </Link>
    </div>
  );
}
