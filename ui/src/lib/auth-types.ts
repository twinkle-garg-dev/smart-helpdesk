import type { FieldErrors } from "@/lib/validation";

/** State returned by the login / sign-up server actions to their forms. Never contains the password. */
export type AuthFormState = {
  error?: string;
  notice?: string;
  fieldErrors?: FieldErrors;
  values?: { email?: string; firstName?: string; lastName?: string };
};
