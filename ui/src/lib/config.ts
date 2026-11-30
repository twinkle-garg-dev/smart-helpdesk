// Server-side configuration. None of these start with NEXT_PUBLIC_, so Next.js never ships them to the
// browser: the Supabase anon key and the Ticket Service address stay on the server.

export function getSupabaseConfig(): { url: string; anonKey: string } {
  const url = process.env.SUPABASE_URL;
  const anonKey = process.env.SUPABASE_ANON_KEY;
  if (!url || !anonKey) {
    throw new Error("SUPABASE_URL and SUPABASE_ANON_KEY must be set (see ui/.env.example)");
  }
  return { url, anonKey };
}

export function getTicketServiceUrl(): string {
  const url = process.env.TICKET_SERVICE_URL;
  if (!url) {
    throw new Error("TICKET_SERVICE_URL must be set (see ui/.env.example)");
  }
  return url.replace(/\/+$/, "");
}
