"use client";

import { useActionState } from "react";
import Link from "next/link";
import { startSession } from "@/app/auth-actions";
import { Notice } from "@/components/auth/notice";
import { Button } from "@/components/ui/button";
import { Input, Label } from "@/components/ui/input";
import { PasswordInput } from "@/components/ui/password-input";
import { useMessages } from "@/components/i18n/i18n-provider";

export function LoginForm({
  destination,
  sessionExpired,
  passwordChanged,
}: {
  destination?: string;
  sessionExpired: boolean;
  passwordChanged: boolean;
}) {
  const [status, action, sending] = useActionState(startSession, undefined);
  const { t } = useMessages();

  return (
    <form action={action} className="flex flex-col gap-4">
      <input type="hidden" name="next" value={destination ?? ""} />
      {status ? (
        <Notice tone="error">{status.error}</Notice>
      ) : (
        <>
          {sessionExpired && <Notice tone="info">{t.auth.login.sessionExpired}</Notice>}
          {passwordChanged && <Notice tone="info">{t.auth.login.passwordChanged}</Notice>}
        </>
      )}
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="email">{t.common.email}</Label>
        <Input
          id="email"
          name="email"
          type="email"
          autoComplete="email"
          required
          autoFocus
          defaultValue={status?.values.email}
        />
      </div>
      <div className="flex flex-col gap-1.5">
        <div className="flex items-baseline justify-between">
          <Label htmlFor="password">{t.common.password}</Label>
          <Link href="/forgot-password" className="text-[12px] text-muted underline-offset-4 hover:text-foreground hover:underline">
            {t.auth.login.forgot}
          </Link>
        </div>
        <PasswordInput id="password" name="password" autoComplete="current-password" required />
      </div>
      <Button type="submit" disabled={sending} className="mt-2 justify-center">
        {sending ? t.auth.login.submitting : t.auth.login.submit}
      </Button>
    </form>
  );
}
