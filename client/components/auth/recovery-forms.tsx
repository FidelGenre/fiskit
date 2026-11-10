"use client";

import { useActionState } from "react";
import Link from "next/link";
import { requestReset, resetPassword } from "@/app/auth-actions";
import { Notice } from "@/components/auth/notice";
import { Button } from "@/components/ui/button";
import { Input, Label } from "@/components/ui/input";
import { PasswordInput } from "@/components/ui/password-input";
import { useMessages } from "@/components/i18n/i18n-provider";

const MIN_PASSWORD = 10;

/** Requests the password-reset link. */
export function ForgotPasswordForm() {
  const [status, action, sending] = useActionState(requestReset, undefined);
  const { t } = useMessages();

  if (status?.ok) {
    return (
      <div className="flex flex-col gap-4">
        <Notice tone="info">{t.auth.forgot.sent}</Notice>
        <Link href="/login" className="text-center text-[13px] text-foreground underline-offset-4 hover:underline">
          {t.auth.forgot.backToLogin}
        </Link>
      </div>
    );
  }

  return (
    <form action={action} className="flex flex-col gap-4">
      {status?.error && <Notice tone="error">{status.error}</Notice>}
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="email">{t.auth.forgot.email}</Label>
        <Input id="email" name="email" type="email" autoComplete="email" required autoFocus />
      </div>
      <Button type="submit" disabled={sending} className="mt-2 justify-center">
        {sending ? t.auth.forgot.submitting : t.auth.forgot.submit}
      </Button>
    </form>
  );
}

/** Sets the new password with the link's token. */
export function ResetPasswordForm({ token }: { token: string }) {
  const [status, action, sending] = useActionState(resetPassword, undefined);
  const { t } = useMessages();
  const invalidLink = status?.field === "token";

  return (
    <form action={action} className="flex flex-col gap-4">
      <input type="hidden" name="token" value={token} />
      {status?.error && (
        <Notice tone="error">
          {status.error}{" "}
          {invalidLink && (
            <Link href="/forgot-password" className="underline underline-offset-4">
              {t.auth.reset.requestAnother}
            </Link>
          )}
        </Notice>
      )}
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="password">{t.auth.reset.newPassword}</Label>
        <PasswordInput
          id="password"
          name="password"
          autoComplete="new-password"
          required
          minLength={MIN_PASSWORD}
          maxLength={128}
          autoFocus
          aria-invalid={status?.field === "password" ? true : undefined}
          aria-describedby="password-help"
        />
        <p id="password-help" className="text-[12px] text-subtle">
          {t.auth.reset.help(MIN_PASSWORD)}
        </p>
      </div>
      <Button type="submit" disabled={sending} className="mt-2 justify-center">
        {sending ? t.auth.reset.submitting : t.auth.reset.submit}
      </Button>
    </form>
  );
}
