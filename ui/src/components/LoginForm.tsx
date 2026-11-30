"use client";

import Link from "next/link";
import { useActionState } from "react";
import { login } from "@/lib/auth-actions";
import type { AuthFormState } from "@/lib/auth-types";
import { tenantPath } from "@/lib/tenant";
import { FormMessage, primaryButton } from "@/components/AuthCard";
import { TextField } from "@/components/TextField";

export function LoginForm({ tenant }: { tenant: string }) {
  const [state, formAction, pending] = useActionState<AuthFormState, FormData>(login.bind(null, tenant), {});

  return (
    <form action={formAction} className="space-y-4" noValidate>
      <FormMessage error={state.error} notice={state.notice} />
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
        label="Password"
        name="password"
        type="password"
        autoComplete="current-password"
        error={state.fieldErrors?.password}
        required
      />
      <button type="submit" disabled={pending} className={primaryButton}>
        {pending ? "Logging in…" : "Log in"}
      </button>
      <p className="text-sm text-neutral-600 dark:text-neutral-400">
        New here?{" "}
        <Link href={tenantPath(tenant, "/signup")} className="text-blue-600 underline">
          Create an account
        </Link>
      </p>
    </form>
  );
}
