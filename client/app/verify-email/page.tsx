import { Suspense } from "react";
import Link from "next/link";
import { CheckCircle2 } from "lucide-react";
import { verificarEmail } from "@/app/auth-actions";
import { Aviso, AuthShell } from "@/components/auth/auth-shell";
import { Skeleton } from "@/components/ui/skeleton";

export const metadata = { title: "Confirmar email", referrer: "no-referrer" } as const;

export default function VerifyEmailPage({ searchParams }: PageProps<"/verify-email">) {
  return (
    <AuthShell
      titulo="Confirmación de email"
      descripcion="Con el email confirmado podés usar el modo live."
      pie={
        <Link href="/dashboard" className="text-foreground underline-offset-4 hover:underline">
          Ir al dashboard
        </Link>
      }
    >
      <Suspense fallback={<Skeleton className="h-16" />}>
        <Resultado searchParams={searchParams} />
      </Suspense>
    </AuthShell>
  );
}

/**
 * Confirma al abrir el enlace: no hace falta estar logueado, el token del email alcanza.
 * Confirms on open: no login needed, the email's token is enough.
 */
async function Resultado({ searchParams }: { searchParams: PageProps<"/verify-email">["searchParams"] }) {
  const { token } = await searchParams;
  const estado = typeof token === "string" && token ? await verificarEmail(token) : undefined;
  if (estado?.ok) {
    return (
      <p role="status" className="flex items-center gap-2 text-sm">
        <CheckCircle2 className="h-4 w-4 text-good" aria-hidden />
        Listo, tu email quedó confirmado.
      </p>
    );
  }
  return (
    <Aviso tono="error">
      {estado?.error ?? "Falta el enlace del email."} Desde el dashboard podés pedir que te lo mandemos de nuevo.
    </Aviso>
  );
}
