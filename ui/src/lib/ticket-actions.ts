"use server";

import { redirect } from "next/navigation";
import { getApiClient } from "@/lib/api/client";
import { describeCreateFailure } from "@/lib/api/problems";
import { getAccessToken } from "@/lib/session";
import { isValidTenantSlug, tenantPath } from "@/lib/tenant";
import type { TicketFormState } from "@/lib/ticket-types";
import { validateTicket } from "@/lib/validation";

function text(formData: FormData, name: string): string {
  const value = formData.get(name);
  return typeof value === "string" ? value : "";
}

/** Server Action behind the "new ticket" form. */
export async function createTicket(
  tenant: string,
  _previous: TicketFormState,
  formData: FormData,
): Promise<TicketFormState> {
  if (!isValidTenantSlug(tenant)) {
    return { error: "This support portal does not exist." };
  }
  // Trimmed like the backend does, so "  ab  " is judged as 2 characters here as well.
  const title = text(formData, "title").trim();
  const description = text(formData, "description").trim();
  const values = { title, description };

  const fieldErrors = validateTicket({ title, description });
  if (Object.keys(fieldErrors).length > 0) {
    return { fieldErrors, values };
  }

  // Only the access token is sent. Tenant and owner are decided by the backend from the verified JWT.
  const accessToken = await getAccessToken();
  if (!accessToken) {
    redirect(tenantPath(tenant, "/login"));
  }

  let ticketId: string;
  try {
    ticketId = (await getApiClient().createTicket(accessToken, { title, description })).id;
  } catch (error) {
    const failure = describeCreateFailure(error);
    if (!failure) {
      throw error; // not a backend answer: a bug, let the error page handle it
    }
    if (failure.kind === "login") {
      redirect(tenantPath(tenant, "/login"));
    }
    return { error: failure.message, values };
  }

  // Outside try/catch: redirect() works by throwing. ?created=1 makes the ticket page say "we received it".
  redirect(`${tenantPath(tenant, `/tickets/${ticketId}`)}?created=1`);
}
