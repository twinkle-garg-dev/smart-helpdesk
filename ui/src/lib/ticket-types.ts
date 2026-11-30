import type { FieldErrors } from "@/lib/validation";

/** State returned by the create-ticket Server Action to its form. `values` keeps what the customer typed. */
export type TicketFormState = {
  error?: string;
  fieldErrors?: FieldErrors;
  values?: { title?: string; description?: string };
};
