// M0 acceptance: every service exposes a health endpoint. proxy.ts skips this path.
export function GET() {
  return Response.json({ status: "ok" });
}
