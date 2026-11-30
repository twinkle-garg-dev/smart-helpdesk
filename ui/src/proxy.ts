import { NextResponse, type NextRequest } from "next/server";
import { decideRedirect } from "@/lib/routing";
import { updateSession } from "@/lib/supabase/proxy";

// Next.js 16 calls what used to be middleware "proxy". It runs before each page request.
export async function proxy(request: NextRequest) {
  const { response, user } = await updateSession(request);

  const target = decideRedirect(request.nextUrl.pathname, user !== null);
  if (target) {
    const url = request.nextUrl.clone();
    url.pathname = target;
    url.search = "";
    const redirect = NextResponse.redirect(url);
    // keep any refreshed session cookies on the redirect response too
    response.cookies.getAll().forEach((cookie) => redirect.cookies.set(cookie));
    return redirect;
  }
  return response;
}

export const config = {
  // Skip static files and the health endpoint.
  matcher: ["/((?!_next/static|_next/image|favicon.ico|api/health).*)"],
};
