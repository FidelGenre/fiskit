"use client";

import { useActionState } from "react";
import { Check } from "lucide-react";
import { supportAction } from "@/app/admin-actions";
import { Button } from "@/components/ui/button";
import { useMessages } from "@/components/i18n/i18n-provider";

type Action = "resend-verification" | "mark-verified" | "password-reset";

/** One support action on the owner's account; it says when it is done, or why it could not. */
function SupportButton({ id, action, label }: { id: string; action: Action; label: string }) {
  const { t } = useMessages();
  const [state, run, running] = useActionState(supportAction, undefined);
  return (
    <form action={run} className="flex flex-col items-start gap-1">
      <input type="hidden" name="id" value={id} />
      <input type="hidden" name="action" value={action} />
      <Button type="submit" variant="secondary" size="sm" disabled={running}>
        {state?.done && !running ? <Check className="h-3.5 w-3.5 text-good" aria-hidden /> : null}
        {label}
      </Button>
      {state?.done && !running && (
        <p role="status" className="text-[12px] text-good">
          {t.admin.detail.sent}
        </p>
      )}
      {state?.error && (
        <p role="alert" className="text-[12px] text-critical">
          {state.error}
        </p>
      )}
    </form>
  );
}

export function SupportActions({ id, verified }: { id: string; verified: boolean }) {
  const { t } = useMessages();
  const d = t.admin.detail;
  return (
    <div className="flex flex-wrap items-start gap-2">
      {!verified && <SupportButton id={id} action="resend-verification" label={d.resendVerification} />}
      {!verified && <SupportButton id={id} action="mark-verified" label={d.markVerified} />}
      <SupportButton id={id} action="password-reset" label={d.passwordReset} />
    </div>
  );
}
