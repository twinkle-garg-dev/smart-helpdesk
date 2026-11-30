"use server";

import { redirect } from "next/navigation";
import { createSupabaseServerClient } from "@/lib/supabase/server";
import { mapSignInError, mapSignUpError } from "@/lib/auth-errors";
import type { AuthFormState } from "@/lib/auth-types";
import { isValidTenantSlug, tenantPath } from "@/lib/tenant";
import { validateLogin, validateSignup } from "@/lib/validation";

function text(formData: FormData, name: string): string {
  const value = formData.get(name);
  return typeof value === "string" ? value : "";
}

export async function login(tenant: string, _previous: AuthFormState, formData: FormData): Promise<AuthFormState> {
  if (!isValidTenantSlug(tenant)) {
    return { error: "This support portal does not exist." };
  }
  const email = text(formData, "email").trim();
  const password = text(formData, "password");

  const fieldErrors = validateLogin({ email, password });
  if (Object.keys(fieldErrors).length > 0) {
    return { fieldErrors, values: { email } };
  }

  const supabase = await createSupabaseServerClient();
  const { error } = await supabase.auth.signInWithPassword({ email, password });
  if (error) {
    return { error: mapSignInError(error), values: { email } };
  }
  redirect(tenantPath(tenant, "/tickets")); // outside try/catch: redirect() works by throwing
}

export async function signup(tenant: string, _previous: AuthFormState, formData: FormData): Promise<AuthFormState> {
  if (!isValidTenantSlug(tenant)) {
    return { error: "This support portal does not exist." };
  }
  const email = text(formData, "email").trim();
  const password = text(formData, "password");
  const firstName = text(formData, "firstName").trim();
  const lastName = text(formData, "lastName").trim();
  const values = { email, firstName, lastName };

  const fieldErrors = validateSignup({ email, password, firstName, lastName });
  if (Object.keys(fieldErrors).length > 0) {
    return { fieldErrors, values };
  }

  const supabase = await createSupabaseServerClient();
  const { data, error } = await supabase.auth.signUp({
    email,
    password,
    options: {
      // The portal slug travels as metadata only. The sign-up trigger resolves the real tenant and always
      // creates a customer: user_type is never sent from here (docs/TECH_SPEC.md section 3).
      data: { tenant_slug: tenant, first_name: firstName, last_name: lastName },
    },
  });
  if (error) {
    return { error: mapSignUpError(error), values };
  }
  if (!data.session) {
    // Email confirmation is switched on: no session until the user confirms.
    return { notice: "Account created. Check your email to confirm your address, then log in.", values: { email } };
  }
  redirect(tenantPath(tenant, "/tickets"));
}

export async function logout(tenant: string): Promise<void> {
  const supabase = await createSupabaseServerClient();
  await supabase.auth.signOut();
  redirect(isValidTenantSlug(tenant) ? tenantPath(tenant, "/login") : "/");
}
