import type { Problem } from "@/lib/api/problems";
import { SignOutButton } from "@/components/SignOutButton";

/** Shows a failed backend call to the customer (see describeProblem). */
export function ApiProblem({ problem, tenant }: { problem: Problem; tenant: string }) {
  return (
    <div role="alert" className="mx-auto mt-8 max-w-lg rounded-lg border border-amber-300 bg-amber-50 p-6 text-amber-950 dark:border-amber-800 dark:bg-amber-950 dark:text-amber-100">
      <h1 className="text-lg font-semibold">{problem.title}</h1>
      <p className="mt-3 text-sm">{problem.message}</p>
      {problem.reference ? (
        <p className="mt-3 text-xs opacity-80">
          Reference for support: <code>{problem.reference}</code>
        </p>
      ) : null}
      {problem.kind === "session" ? (
        <div className="mt-4">
          <SignOutButton tenant={tenant} />
        </div>
      ) : null}
    </div>
  );
}
