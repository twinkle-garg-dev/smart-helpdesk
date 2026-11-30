"use client";

import Link from "next/link";
import { useActionState } from "react";
import { createTicket } from "@/lib/ticket-actions";
import type { TicketFormState } from "@/lib/ticket-types";
import { ticketListHref } from "@/lib/tickets";
import {
  TICKET_DESCRIPTION_MAX,
  TICKET_DESCRIPTION_MIN,
  TICKET_TITLE_MAX,
  TICKET_TITLE_MIN,
} from "@/lib/validation";
import { FormMessage, primaryButton } from "@/components/AuthCard";
import { TextAreaField } from "@/components/TextAreaField";
import { TextField } from "@/components/TextField";

export function TicketForm({ tenant }: { tenant: string }) {
  const [state, formAction, pending] = useActionState<TicketFormState, FormData>(createTicket.bind(null, tenant), {});

  return (
    <form action={formAction} className="space-y-4" noValidate>
      <FormMessage error={state.error} />
      <TextField
        label="Title"
        name="title"
        defaultValue={state.values?.title}
        error={state.fieldErrors?.title}
        maxLength={TICKET_TITLE_MAX}
        hint={`A short summary, ${TICKET_TITLE_MIN}–${TICKET_TITLE_MAX} characters.`}
        required
      />
      <TextAreaField
        label="Describe the problem"
        name="description"
        defaultValue={state.values?.description}
        error={state.fieldErrors?.description}
        maxLength={TICKET_DESCRIPTION_MAX}
        hint={`What happened, and what did you expect? ${TICKET_DESCRIPTION_MIN}–${TICKET_DESCRIPTION_MAX} characters.`}
        required
      />
      <div className="flex items-center gap-4">
        {/* disabled while sending, so a double click cannot create two tickets */}
        <button type="submit" disabled={pending} className={`${primaryButton} sm:w-auto`}>
          {pending ? "Sending…" : "Submit ticket"}
        </button>
        <Link href={ticketListHref(tenant)} className="text-sm text-neutral-600 underline dark:text-neutral-400">
          Cancel
        </Link>
      </div>
    </form>
  );
}
