"use client";

import { useActionState } from "react";
import { MailWarning } from "lucide-react";
import { resendVerification } from "@/app/auth-actions";
import { useMessages } from "@/components/i18n/i18n-provider";

/** Shown until the email is confirmed: live keys cannot be created without it. */
export function VerifyBanner({ email }: { email: string }) {
  const [status, action, sending] = useActionState(resendVerification, undefined);
  const { t } = useMessages();

  return (
    <div className="flex flex-wrap items-center justify-center gap-x-3 gap-y-1 border-b border-border bg-surface-raised px-4 py-2 text-center text-xs">
      <span className="flex items-center gap-2">
        <MailWarning className="h-3.5 w-3.5 text-warning" aria-hidden />
        {t.dashboard.verify.banner(email)}
      </span>
      {status?.ok ? (
        <span role="status" className="text-muted">
          {t.dashboard.verify.sent}
        </span>
      ) : (
        <form action={action}>
          <button
            type="submit"
            disabled={sending}
            className="font-medium text-foreground underline underline-offset-4 disabled:opacity-60"
          >
            {sending ? t.dashboard.verify.sending : t.dashboard.verify.resend}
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
