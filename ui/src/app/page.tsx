import Link from "next/link";

// Seeded development tenants (ticket-service/src/main/resources/db/seed/R__dev_seed.sql).
const DEV_PORTALS = [
  { slug: "shopkart", name: "ShopKart" },
  { slug: "abc-college", name: "ABC College" },
];

export default function Home() {
  return (
    <main className="mx-auto mt-16 w-full max-w-xl px-6">
      <h1 className="text-2xl font-semibold">Smart Helpdesk</h1>
      <p className="mt-3 text-neutral-600 dark:text-neutral-400">
        Open your company&apos;s support portal using the address it gave you, for example{" "}
        <code className="rounded bg-neutral-100 px-1.5 py-0.5 text-sm dark:bg-neutral-900">/your-company</code>.
      </p>
      {process.env.NODE_ENV !== "production" ? (
        <div className="mt-8">
          <h2 className="text-sm font-medium uppercase tracking-wide text-neutral-500">Development portals</h2>
          <ul className="mt-2 space-y-1">
            {DEV_PORTALS.map((portal) => (
              <li key={portal.slug}>
                <Link href={`/${portal.slug}`} className="text-blue-600 underline">
                  {portal.name}
                </Link>{" "}
                <span className="text-sm text-neutral-500">/{portal.slug}</span>
              </li>
            ))}
          </ul>
        </div>
      ) : null}
    </main>
  );
}
