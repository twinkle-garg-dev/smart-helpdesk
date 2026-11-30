"use client";

export default function ErrorPage({ reset }: { error: Error & { digest?: string }; reset: () => void }) {
  // The error itself is deliberately not shown: it may contain internal details.
  return (
    <main className="mx-auto mt-16 w-full max-w-xl px-6">
      <h1 className="text-2xl font-semibold">Something went wrong</h1>
      <p className="mt-3 text-neutral-600 dark:text-neutral-400">
        An unexpected problem occurred. Please try again. If it keeps happening, contact support.
      </p>
      <button
        type="button"
        onClick={reset}
        className="mt-6 rounded-md bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-700"
      >
        Try again
      </button>
    </main>
  );
}
