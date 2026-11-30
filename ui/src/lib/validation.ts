// Form checks that give instant feedback. The server stays the authority: Supabase and the Ticket Service
// validate again, and their answers are shown if they disagree.

export const PASSWORD_MIN_LENGTH = 6; // matches minimum_password_length in supabase/config.jsonc
export const NAME_MAX_LENGTH = 100;

// Same limits as the CHECK constraints on the tickets table and the backend's CreateTicketRequest.
export const TICKET_TITLE_MIN = 3;
export const TICKET_TITLE_MAX = 200;
export const TICKET_DESCRIPTION_MIN = 10;
export const TICKET_DESCRIPTION_MAX = 5000;

export type FieldErrors = Partial<
  Record<"email" | "password" | "firstName" | "lastName" | "title" | "description", string>
>;

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export function validateLogin(input: { email: string; password: string }): FieldErrors {
  const errors: FieldErrors = {};
  if (!EMAIL_PATTERN.test(input.email)) {
    errors.email = "Enter a valid email address.";
  }
  if (input.password.length === 0) {
    errors.password = "Enter your password.";
  }
  return errors;
}

export function validateSignup(input: {
  email: string;
  password: string;
  firstName: string;
  lastName: string;
}): FieldErrors {
  const errors: FieldErrors = {};
  if (!EMAIL_PATTERN.test(input.email)) {
    errors.email = "Enter a valid email address.";
  }
  if (input.password.length < PASSWORD_MIN_LENGTH) {
    errors.password = `Use at least ${PASSWORD_MIN_LENGTH} characters.`;
  }
  if (input.firstName.length === 0) {
    errors.firstName = "Enter your first name.";
  } else if (input.firstName.length > NAME_MAX_LENGTH) {
    errors.firstName = `Use at most ${NAME_MAX_LENGTH} characters.`;
  }
  if (input.lastName.length > NAME_MAX_LENGTH) {
    errors.lastName = `Use at most ${NAME_MAX_LENGTH} characters.`;
  }
  return errors;
}

/** Expects trimmed values, like the backend (which trims before it validates). */
export function validateTicket(input: { title: string; description: string }): FieldErrors {
  const errors: FieldErrors = {};
  if (input.title.length < TICKET_TITLE_MIN) {
    errors.title = `Write a title of at least ${TICKET_TITLE_MIN} characters.`;
  } else if (input.title.length > TICKET_TITLE_MAX) {
    errors.title = `Use at most ${TICKET_TITLE_MAX} characters (you wrote ${input.title.length}).`;
  }
  if (input.description.length < TICKET_DESCRIPTION_MIN) {
    errors.description = `Describe the problem in at least ${TICKET_DESCRIPTION_MIN} characters.`;
  } else if (input.description.length > TICKET_DESCRIPTION_MAX) {
    errors.description = `Use at most ${TICKET_DESCRIPTION_MAX} characters (you wrote ${input.description.length}).`;
  }
  return errors;
}
