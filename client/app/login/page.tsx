import { Suspense } from "react";
import Link from "next/link";
import { AuthShell } from "@/components/auth/auth-shell";
import { LoginForm } from "@/components/auth/login-form";
import { Skeleton } from "@/components/ui/skeleton";

export const metadata = { title: "Ingresar" };

export default function LoginPage({ searchParams }: PageProps<"/login">) {
  return (
    <AuthShell
      titulo="Ingresá a tu cuenta"
      descripcion="Gestioná tus API keys, certificados y facturas."
      pie={
        <>
          ¿No tenés cuenta?{" "}
          <Link href="/signup" className="text-foreground underline-offset-4 hover:underline">
            Creá una gratis
          </Link>
        </>
      }
    >
      {/* Los parámetros de la URL son datos de la petición: van dentro de Suspense */}
      <Suspense fallback={<Skeleton className="h-52" />}>
        <Formulario searchParams={searchParams} />
      </Suspense>
    </AuthShell>
  );
}

async function Formulario({ searchParams }: { searchParams: PageProps<"/login">["searchParams"] }) {
  const { next, expired, reset } = await searchParams;
  return (
    <LoginForm
      destino={typeof next === "string" ? next : undefined}
      sesionVencida={expired === "1"}
      contraseniaCambiada={reset === "1"}
    />
  );
}
