"use client";

import { useState, type FormEvent } from "react";
import { CheckCircle2, Loader2 } from "lucide-react";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import { Input, Label } from "@/components/ui/input";
import { PasswordInput } from "@/components/ui/password-input";
import { useMessages } from "@/components/i18n/i18n-provider";
import { passwordChanged } from "@/app/auth-actions";
import type { Account, ApiError } from "@/lib/types";

async function send(path: string, method: "PUT" | "POST", body: unknown): Promise<string | null> {
  const response = await fetch(`/api/internal/${path}`, {
    method,
    headers: { "content-type": "application/json" },
    body: JSON.stringify(body),
  });
  if (response.ok) return null;
  return ((await response.json()) as ApiError).error.message;
}

/** The person's name and the company's name; the email is shown but changed through support. */
export function ProfileForm({ account }: { account: Account }) {
  const { t } = useMessages();
  const m = t.account;
  const [name, setName] = useState(account.name);
  const [company, setCompany] = useState(account.company_name);
  const [sending, setSending] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [saved, setSaved] = useState(false);

  async function save(event: FormEvent) {
    event.preventDefault();
    setSending(true);
    setError(null);
    setSaved(false);
    try {
      const failure = await send("account", "PUT", { name, company });
      if (failure) setError(failure);
      else setSaved(true);
    } catch {
      setError(t.common.serverUnreachableShort);
    } finally {
      setSending(false);
    }
  }

  return (
    <Card className="p-5 sm:p-6">
      <form onSubmit={save} className="grid gap-4 sm:grid-cols-2" noValidate>
        <div>
          <Label htmlFor="account-name">{m.name}</Label>
          <Input id="account-name" className="mt-2" value={name} maxLength={120} autoComplete="name"
            onChange={(e) => { setName(e.target.value); setSaved(false); }} />
        </div>
        <div>
          <Label htmlFor="account-company">{m.company}</Label>
          <Input id="account-company" className="mt-2" value={company} maxLength={200} autoComplete="organization"
            onChange={(e) => { setCompany(e.target.value); setSaved(false); }} />
        </div>
        <div className="sm:col-span-2">
          <Label htmlFor="account-email">{m.email}</Label>
          <div className="mt-2 flex flex-wrap items-center gap-2">
            <Input id="account-email" value={account.email} readOnly disabled className="sm:max-w-sm" />
            <Badge tone={account.email_verified ? "good" : "warning"}>
              {account.email_verified ? m.verified : m.notVerified}
            </Badge>
          </div>
          <p className="mt-2 text-xs text-subtle">{m.emailHelp}</p>
        </div>
        <div className="flex flex-col gap-3 sm:col-span-2 sm:flex-row sm:items-center">
          <Button type="submit" disabled={sending || !name.trim() || !company.trim()} className="self-start">
            {sending && <Loader2 className="h-4 w-4 animate-spin" />}
            {t.common.save}
          </Button>
          {saved && (
            <p className="flex items-center gap-1.5 text-[13px] text-muted" role="status">
              <CheckCircle2 className="h-4 w-4 text-good" aria-hidden />
              {m.saved}
            </p>
          )}
          {error && <p className="text-[13px] text-critical" role="alert">{error}</p>}
        </div>
      </form>
    </Card>
  );
}

/** Changes the password; every session closes, so the person signs in again with the new one. */
export function PasswordForm() {
  const { t } = useMessages();
  const m = t.account;
  const [current, setCurrent] = useState("");
  const [next, setNext] = useState("");
  const [repeat, setRepeat] = useState("");
  const [sending, setSending] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const mismatch = repeat.length > 0 && next !== repeat;

  async function save(event: FormEvent) {
    event.preventDefault();
    setSending(true);
    setError(null);
    try {
      const failure = await send("account/password", "POST", { current_password: current, new_password: next });
      if (failure) {
        setError(failure);
        return;
      }
      await passwordChanged();
    } catch {
      setError(t.common.serverUnreachableShort);
    } finally {
      setSending(false);
    }
  }

  return (
    <Card className="p-5 sm:p-6">
      <form onSubmit={save} className="grid gap-4 sm:max-w-md" noValidate>
        <div>
          <Label htmlFor="password-current">{m.currentPassword}</Label>
          <div className="mt-2">
            <PasswordInput id="password-current" value={current} autoComplete="current-password"
            onChange={(e) => setCurrent(e.target.value)} />
          </div>
        </div>
        <div>
          <Label htmlFor="password-new">{m.newPassword}</Label>
          <div className="mt-2">
            <PasswordInput id="password-new" value={next} autoComplete="new-password"
            onChange={(e) => setNext(e.target.value)} />
          </div>
          <p className="mt-2 text-xs text-subtle">{m.passwordHelp}</p>
        </div>
        <div>
          <Label htmlFor="password-repeat">{m.repeatPassword}</Label>
          <div className="mt-2">
            <PasswordInput id="password-repeat" value={repeat} autoComplete="new-password"
            aria-invalid={mismatch} onChange={(e) => setRepeat(e.target.value)} />
          </div>
          {mismatch && <p className="mt-2 text-xs text-critical">{m.mismatch}</p>}
        </div>
        {error && <p className="text-[13px] text-critical" role="alert">{error}</p>}
        <Button type="submit" disabled={sending || !current || next.length < 10 || next !== repeat} className="self-start">
          {sending && <Loader2 className="h-4 w-4 animate-spin" />}
          {m.changePassword}
        </Button>
      </form>
    </Card>
  );
}
