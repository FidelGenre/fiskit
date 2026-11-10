"use client";

import { useActionState } from "react";
import { startAdminSession } from "@/app/admin-actions";
import { Notice } from "@/components/auth/notice";
import { Button } from "@/components/ui/button";
import { Input, Label } from "@/components/ui/input";
import { PasswordInput } from "@/components/ui/password-input";
import { useMessages } from "@/components/i18n/i18n-provider";

export function AdminLoginForm({ sessionExpired }: { sessionExpired: boolean }) {
  const [status, action, sending] = useActionState(startAdminSession, undefined);
  const { t } = useMessages();

  return (
    <form action={action} className="flex flex-col gap-4">
      {status ? (
        <Notice tone="error">{status.error}</Notice>
      ) : (
        sessionExpired && <Notice tone="info">{t.admin.login.sessionExpired}</Notice>
      )}
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="email">{t.common.email}</Label>
        <Input id="email" name="email" type="email" autoComplete="username" required autoFocus defaultValue={status?.email} />
      </div>
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="password">{t.common.password}</Label>
        <PasswordInput id="password" name="password" autoComplete="current-password" required />
      </div>
      <Button type="submit" disabled={sending} className="mt-2 justify-center">
        {sending ? t.admin.login.submitting : t.admin.login.submit}
      </Button>
    </form>
  );
}
