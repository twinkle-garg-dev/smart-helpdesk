import Link from "next/link";

export default function NotFound() {
  return (
    <main className="mx-auto mt-16 w-full max-w-xl px-6">
      <h1 className="text-2xl font-semibold">Page not found</h1>
      <p className="mt-3 text-neutral-600 dark:text-neutral-400">
        We could not find what you were looking for. Check the address, or{" "}
        <Link href="/" className="text-blue-600 underline">
          go to the start page
        </Link>
        .
      </p>
    </main>
  );
}
