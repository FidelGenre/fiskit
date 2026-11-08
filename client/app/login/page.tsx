import { Suspense } from "react";
import Link from "next/link";
import { AuthShell } from "@/components/auth/auth-shell";
import { LoginForm } from "@/components/auth/login-form";
import { Skeleton } from "@/components/ui/skeleton";

export const metadata = { title: "Ingresar" };

export default function LoginPage({ searchParams }: PageProps<"/login">) {
  return (
    <AuthShell
      title="Ingresá a tu cuenta"
      description="Gestioná tus API keys, certificados y facturas."
      pie={
        <>
          ¿No tenés cuenta?{" "}
          <Link href="/signup" className="text-foreground underline-offset-4 hover:underline">
            Creá una gratis
          </Link>
        </>
      }
    >
      {/* URL parameters are request data: they go inside Suspense */}
      <Suspense fallback={<Skeleton className="h-52" />}>
        <Form searchParams={searchParams} />
      </Suspense>
    </AuthShell>
  );
}

async function Form({ searchParams }: { searchParams: PageProps<"/login">["searchParams"] }) {
  const { next, expired, reset } = await searchParams;
  return (
    <LoginForm
      destination={typeof next === "string" ? next : undefined}
      sessionExpired={expired === "1"}
      passwordChanged={reset === "1"}
    />
  );
}
