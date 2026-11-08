"use client";

import { useActionState } from "react";
import { MailWarning } from "lucide-react";
import { reenviarVerificacion } from "@/app/auth-actions";

/**
 * Aviso mientras el email no está confirmado: sin confirmarlo no se pueden crear claves live.
 * Shown until the email is confirmed; live keys require it.
 */
export function VerifyBanner({ email }: { email: string }) {
  const [estado, accion, enviando] = useActionState(reenviarVerificacion, undefined);

  return (
    <div className="flex flex-wrap items-center justify-center gap-x-3 gap-y-1 border-b border-border bg-surface-raised px-4 py-2 text-center text-xs">
      <span className="flex items-center gap-2">
        <MailWarning className="h-3.5 w-3.5 text-warning" aria-hidden />
        Confirmá tu email ({email}) para usar el modo live.
      </span>
      {estado?.ok ? (
        <span role="status" className="text-muted">
          Listo, te mandamos otro enlace.
        </span>
      ) : (
        <form action={accion}>
          <button
            type="submit"
            disabled={enviando}
            className="font-medium text-foreground underline underline-offset-4 disabled:opacity-60"
          >
            {enviando ? "Enviando…" : "Reenviar email"}
          </button>
        </form>
      )}
      {estado?.error && (
        <span role="alert" className="text-critical">
          {estado.error}
        </span>
      )}
    </div>
  );
}
