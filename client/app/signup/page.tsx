import Link from "next/link";
import { AuthShell } from "@/components/auth/auth-shell";
import { SignupForm } from "@/components/auth/signup-form";

export const metadata = { title: "Crear cuenta" };

export default function SignupPage() {
  return (
    <AuthShell
      titulo="Creá tu cuenta"
      descripcion="Empezá a facturar en homologación en minutos, sin tarjeta."
      pie={
        <>
          ¿Ya tenés cuenta?{" "}
          <Link href="/login" className="text-foreground underline-offset-4 hover:underline">
            Ingresá
          </Link>
        </>
      }
    >
      <SignupForm />
    </AuthShell>
  );
}
