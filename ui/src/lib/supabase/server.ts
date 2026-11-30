import { createServerClient } from "@supabase/ssr";
import { cookies } from "next/headers";
import { getSupabaseConfig } from "@/lib/config";

/**
 * Supabase client for Server Components and Server Actions. The session lives in cookies; this client
 * reads them and writes refreshed ones. Supabase is used for AUTHENTICATION ONLY (golden rule 2):
 * never read or write application tables through it.
 */
export async function createSupabaseServerClient() {
  const cookieStore = await cookies();
  const { url, anonKey } = getSupabaseConfig();

  return createServerClient(url, anonKey, {
    cookies: {
      getAll: () => cookieStore.getAll(),
      setAll: (cookiesToSet) => {
        try {
          cookiesToSet.forEach(({ name, value, options }) => cookieStore.set(name, value, options));
        } catch {
          // Called from a Server Component, where cookies are read-only. Harmless: proxy.ts refreshes the
          // session on every request and writes the cookies there.
        }
      },
    },
  });
}
