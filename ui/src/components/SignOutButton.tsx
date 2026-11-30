import { logout } from "@/lib/auth-actions";

export function SignOutButton({ tenant, className }: { tenant: string; className?: string }) {
  return (
    <form action={logout.bind(null, tenant)}>
      <button
        type="submit"
        className={
          className ??
          "rounded-md border border-neutral-300 px-3 py-1.5 text-sm hover:bg-neutral-100 dark:border-neutral-700 dark:hover:bg-neutral-900"
        }
      >
        Log out
      </button>
    </form>
  );
}
