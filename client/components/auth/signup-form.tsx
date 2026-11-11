"use client";

import Link from "next/link";
import { useActionState } from "react";
import { createAccount } from "@/app/auth-actions";
import { Notice } from "@/components/auth/notice";
import { Button } from "@/components/ui/button";
import { Input, Label } from "@/components/ui/input";
import { PasswordInput } from "@/components/ui/password-input";
import { useMessages } from "@/components/i18n/i18n-provider";

const MIN_PASSWORD = 10;

export function SignupForm() {
  const [status, action, sending] = useActionState(createAccount, undefined);
  const { t } = useMessages();
  const invalid = (field: string) => (status?.field === field ? true : undefined);

  return (
    <form action={action} className="flex flex-col gap-4">
      {status && <Notice tone="error">{status.error}</Notice>}
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="company_name">{t.auth.signup.company}</Label>
        <Input
          id="company_name"
          name="company_name"
          autoComplete="organization"
          placeholder={t.auth.signup.companyPlaceholder}
          required
          minLength={2}
          maxLength={200}
          autoFocus
          aria-invalid={invalid("company_name")}
          defaultValue={status?.values.company_name}
        />
      </div>
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="name">{t.auth.signup.name}</Label>
        <Input
          id="name"
          name="name"
          autoComplete="name"
          required
          maxLength={100}
          aria-invalid={invalid("name")}
          defaultValue={status?.values.name}
        />
      </div>
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="email">{t.common.email}</Label>
        <Input
          id="email"
          name="email"
          type="email"
          autoComplete="email"
          required
          aria-invalid={invalid("email")}
          defaultValue={status?.values.email}
        />
      </div>
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="password">{t.common.password}</Label>
        <PasswordInput
          id="password"
          name="password"
          autoComplete="new-password"
          required
          minLength={MIN_PASSWORD}
          maxLength={128}
          aria-invalid={invalid("password")}
          aria-describedby="password-help"
        />
        <p id="password-help" className="text-[12px] text-subtle">
          {t.auth.signup.passwordHelp(MIN_PASSWORD)}
        </p>
      </div>
      <Button type="submit" disabled={sending} className="mt-2 justify-center">
        {sending ? t.auth.signup.submitting : t.auth.signup.submit}
      </Button>
      <p className="text-center text-[12px] text-subtle">
        {t.auth.signup.testModeNote}
      </p>
      <p className="text-center text-[12px] text-subtle">
        {t.auth.signup.acceptPrefix}{" "}
        <Link href="/terms" target="_blank" className="underline underline-offset-2 hover:text-foreground">
          {t.auth.signup.acceptTerms}
        </Link>{" "}
        {t.auth.signup.acceptAnd}{" "}
        <Link href="/privacy" target="_blank" className="underline underline-offset-2 hover:text-foreground">
          {t.auth.signup.acceptPrivacy}
        </Link>
        .
      </p>
    </form>
  );
}
