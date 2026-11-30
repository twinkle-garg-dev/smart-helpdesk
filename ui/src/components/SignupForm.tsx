"use client";

import Link from "next/link";
import { useActionState } from "react";
import { signup } from "@/lib/auth-actions";
import type { AuthFormState } from "@/lib/auth-types";
import { PASSWORD_MIN_LENGTH } from "@/lib/validation";
import { tenantPath } from "@/lib/tenant";
import { FormMessage, primaryButton } from "@/components/AuthCard";
import { TextField } from "@/components/TextField";

export function SignupForm({ tenant }: { tenant: string }) {
  const [state, formAction, pending] = useActionState<AuthFormState, FormData>(signup.bind(null, tenant), {});

  return (
    <form action={formAction} className="space-y-4" noValidate>
      <FormMessage error={state.error} notice={state.notice} />
      <TextField
        label="First name"
        name="firstName"
        autoComplete="given-name"
        defaultValue={state.values?.firstName}
        error={state.fieldErrors?.firstName}
        required
      />
      <TextField
        label="Last name (optional)"
        name="lastName"
        autoComplete="family-name"
        defaultValue={state.values?.lastName}
        error={state.fieldErrors?.lastName}
      />
      <TextField
        label="Email"
        name="email"
        type="email"
        autoComplete="email"
        defaultValue={state.values?.email}
        error={state.fieldErrors?.email}
        required
      />
      <TextField
        label={`Password (at least ${PASSWORD_MIN_LENGTH} characters)`}
        name="password"
        type="password"
        autoComplete="new-password"
        error={state.fieldErrors?.password}
        required
      />
      <button type="submit" disabled={pending} className={primaryButton}>
        {pending ? "Creating account…" : "Create account"}
      </button>
      <p className="text-sm text-neutral-600 dark:text-neutral-400">
        Already have an account?{" "}
        <Link href={tenantPath(tenant, "/login")} className="text-blue-600 underline">
          Log in
        </Link>
      </p>
    </form>
  );
}
