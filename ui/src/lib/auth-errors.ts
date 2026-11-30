// Turns Supabase Auth errors into messages a customer can act on. Raw error text is never shown, because it can
// expose internals (for example the database error raised by our sign-up trigger).

type AuthErrorLike = { message?: string; code?: string; status?: number };

export function mapSignInError(error: AuthErrorLike): string {
  if (error.code === "invalid_credentials" || /invalid login credentials/i.test(error.message ?? "")) {
    return "Incorrect email or password.";
  }
  if (error.code === "email_not_confirmed" || /email not confirmed/i.test(error.message ?? "")) {
    return "Please confirm your email address first, then log in.";
  }
  return "We could not log you in right now. Please try again.";
}

export function mapSignUpError(error: AuthErrorLike): string {
  const message = error.message ?? "";
  if (error.code === "user_already_exists" || /already registered|already exists/i.test(message)) {
    return "An account with this email already exists. Try logging in instead.";
  }
  if (error.code === "weak_password" || /password/i.test(message)) {
    return "That password is too weak. Choose a longer or less common one.";
  }
  // Our sign-up trigger rejects an unknown portal address. Supabase reports it as a database error.
  if (/unknown or inactive tenant|database error saving new user/i.test(message)) {
    return "This support portal does not exist or is not accepting sign-ups. Check the address.";
  }
  if (error.status === 429 || error.code === "over_request_rate_limit") {
    return "Too many attempts. Please wait a moment and try again.";
  }
  return "We could not create your account right now. Please try again.";
}
