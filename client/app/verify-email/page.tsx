import { Suspense } from "react";
import Link from "next/link";
import { CheckCircle2 } from "lucide-react";
import { verifyEmail } from "@/app/auth-actions";
import { Notice, AuthShell } from "@/components/auth/auth-shell";
import { Skeleton } from "@/components/ui/skeleton";

export const metadata = { title: "Confirmar email", referrer: "no-referrer" } as const;

export default function VerifyEmailPage({ searchParams }: PageProps<"/verify-email">) {
  return (
    <AuthShell
      title="Confirmación de email"
      description="Con el email confirmado podés usar el modo live."
      pie={
        <Link href="/dashboard" className="text-foreground underline-offset-4 hover:underline">
          Ir al dashboard
        </Link>
      }
    >
      <Suspense fallback={<Skeleton className="h-16" />}>
        <Result searchParams={searchParams} />
      </Suspense>
    </AuthShell>
  );
}

/** Confirms when the link is opened: no login needed, the email's token is enough. */
async function Result({ searchParams }: { searchParams: PageProps<"/verify-email">["searchParams"] }) {
  const { token } = await searchParams;
  const status = typeof token === "string" && token ? await verifyEmail(token) : undefined;
  if (status?.ok) {
    return (
      <p role="status" className="flex items-center gap-2 text-sm">
        <CheckCircle2 className="h-4 w-4 text-good" aria-hidden />
        Listo, tu email quedó confirmado.
      </p>
    );
  }
  return (
    <Notice tone="error">
      {status?.error ?? "Falta el enlace del email."} Desde el dashboard podés pedir que te lo mandemos de nuevo.
    </Notice>
  );
}
