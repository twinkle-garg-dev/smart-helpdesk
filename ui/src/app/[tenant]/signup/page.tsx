import { AuthCard } from "@/components/AuthCard";
import { SignupForm } from "@/components/SignupForm";

export default async function SignupPage({ params }: { params: Promise<{ tenant: string }> }) {
  const { tenant } = await params;
  return (
    <AuthCard title="Create your account">
      <SignupForm tenant={tenant} />
    </AuthCard>
  );
}
