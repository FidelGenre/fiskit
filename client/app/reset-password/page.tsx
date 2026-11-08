import { Suspense } from "react";
import Link from "next/link";
import { Aviso, AuthShell } from "@/components/auth/auth-shell";
import { ResetPasswordForm } from "@/components/auth/recovery-forms";
import { Skeleton } from "@/components/ui/skeleton";

export const metadata = {
  title: "Elegir contraseña nueva",
  // El token viaja en la URL: que no se mande a otros sitios como referrer
  // The token is in the URL: never send it to other sites as the referrer
  referrer: "no-referrer",
} as const;

export default function ResetPasswordPage({ searchParams }: PageProps<"/reset-password">) {
  return (
    <AuthShell
      titulo="Elegí una contraseña nueva"
      descripcion="El enlace sirve una sola vez."
      pie={
        <Link href="/login" className="text-foreground underline-offset-4 hover:underline">
          Volver a ingresar
        </Link>
      }
    >
      <Suspense fallback={<Skeleton className="h-40" />}>
        <Formulario searchParams={searchParams} />
      </Suspense>
    </AuthShell>
  );
}

async function Formulario({ searchParams }: { searchParams: PageProps<"/reset-password">["searchParams"] }) {
  const { token } = await searchParams;
  if (typeof token !== "string" || !token) {
    return (
      <Aviso tono="error">
        Falta el enlace del email.{" "}
        <Link href="/forgot-password" className="underline underline-offset-4">
          Pedí uno nuevo
        </Link>
      </Aviso>
    );
  }
  return <ResetPasswordForm token={token} />;
}
