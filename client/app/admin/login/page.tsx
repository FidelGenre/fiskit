import { Suspense } from "react";
import { AdminLoginForm } from "@/components/admin/admin-login-form";
import { AuthShell } from "@/components/auth/auth-shell";
import { Skeleton } from "@/components/ui/skeleton";

export const metadata = { title: "Admin", robots: { index: false } };

export default function AdminLoginPage({ searchParams }: PageProps<"/admin/login">) {
  return (
    <AuthShell
      title="Panel de admin"
      description="Solo para quienes operan la plataforma. Las empresas ingresan desde /login."
      pie="Las cuentas de admin no se crean desde el alta: se configuran al desplegar."
    >
      <Suspense fallback={<Skeleton className="h-52" />}>
        <Form searchParams={searchParams} />
      </Suspense>
    </AuthShell>
  );
}

async function Form({ searchParams }: { searchParams: PageProps<"/admin/login">["searchParams"] }) {
  const { expired } = await searchParams;
  return <AdminLoginForm sessionExpired={expired === "1"} />;
}
