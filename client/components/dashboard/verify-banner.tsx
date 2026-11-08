"use client";

import { useActionState } from "react";
import { MailWarning } from "lucide-react";
import { resendVerification } from "@/app/auth-actions";

/** Shown until the email is confirmed: live keys cannot be created without it. */
export function VerifyBanner({ email }: { email: string }) {
  const [status, action, sending] = useActionState(resendVerification, undefined);

  return (
    <div className="flex flex-wrap items-center justify-center gap-x-3 gap-y-1 border-b border-border bg-surface-raised px-4 py-2 text-center text-xs">
      <span className="flex items-center gap-2">
        <MailWarning className="h-3.5 w-3.5 text-warning" aria-hidden />
        Confirmá tu email ({email}) para usar el modo live.
      </span>
      {status?.ok ? (
        <span role="status" className="text-muted">
          Listo, te mandamos otro enlace.
        </span>
      ) : (
        <form action={action}>
          <button
            type="submit"
            disabled={sending}
            className="font-medium text-foreground underline underline-offset-4 disabled:opacity-60"
          >
            {sending ? "Enviando…" : "Reenviar email"}
          </button>
        </form>
      )}
      {status?.error && (
        <span role="alert" className="text-critical">
          {status.error}
        </span>
      )}
    </div>
  );
}
