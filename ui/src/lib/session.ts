import { cache } from "react";
import { createSupabaseServerClient } from "@/lib/supabase/server";
import { getApiClient } from "@/lib/api/client";
import { ApiError, ServiceUnavailableError } from "@/lib/api/errors";
import type { Me } from "@/lib/api/types";

/**
 * The logged-in user's access token, or null when logged out. getUser() asks Supabase Auth to verify the
 * session first; only then is the token read. It is forwarded to the Ticket Service, which verifies it again.
 * cache() makes this run once per request even if several components call it.
 */
export const getAccessToken = cache(async (): Promise<string | null> => {
  const supabase = await createSupabaseServerClient();
  const { data: userData } = await supabase.auth.getUser();
  if (!userData.user) {
    return null;
  }
  const { data: sessionData } = await supabase.auth.getSession();
  return sessionData.session?.access_token ?? null;
});

export type MeResult =
  | { kind: "ok"; me: Me }
  | { kind: "session-rejected" } // Supabase says logged in, the Ticket Service refuses the token
  | { kind: "profile-missing" }
  | { kind: "unavailable" };

/** The caller's profile and tenant from the Ticket Service, with expected failures as values, not exceptions. */
export const loadMe = cache(async (accessToken: string): Promise<MeResult> => {
  try {
    return { kind: "ok", me: await getApiClient().getMe(accessToken) };
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) {
      return { kind: "session-rejected" };
    }
    if (error instanceof ApiError && error.status === 404) {
      return { kind: "profile-missing" };
    }
    if (error instanceof ServiceUnavailableError) {
      return { kind: "unavailable" };
    }
    throw error;
  }
});
