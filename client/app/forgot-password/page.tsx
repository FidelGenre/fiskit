import Link from "next/link";
import { AuthShell } from "@/components/auth/auth-shell";
import { ForgotPasswordForm } from "@/components/auth/recovery-forms";

export const metadata = { title: "Recuperar contraseña" };

export default function ForgotPasswordPage() {
  return (
    <AuthShell
      titulo="Recuperá tu contraseña"
      descripcion="Te mandamos un enlace por email para elegir una nueva."
      pie={
        <>
          ¿Te acordaste?{" "}
          <Link href="/login" className="text-foreground underline-offset-4 hover:underline">
            Ingresá
          </Link>
        </>
      }
    >
      <ForgotPasswordForm />
    </AuthShell>
  );
}
