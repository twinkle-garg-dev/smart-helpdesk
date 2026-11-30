import { AuthCard } from "@/components/AuthCard";
import { LoginForm } from "@/components/LoginForm";

export default async function LoginPage({ params }: { params: Promise<{ tenant: string }> }) {
  const { tenant } = await params;
  return (
    <AuthCard title="Log in to your support portal">
      <LoginForm tenant={tenant} />
    </AuthCard>
  );
}
