"use client";

import { useState, type FormEvent } from "react";
import { CheckCircle2, Loader2 } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import { Input, Label } from "@/components/ui/input";
import { useMessages } from "@/components/i18n/i18n-provider";
import type { ApiError, NotificationSettings } from "@/lib/types";

/** Email notices about live invoices: a copy of each one and an alert when one fails. */
export function NotificationsForm({ initial, accountEmail }: { initial: NotificationSettings; accountEmail: string }) {
  const { t } = useMessages();
  const m = t.notifications;
  const [form, setForm] = useState({
    invoice_copies: initial.invoice_copies,
    copy_email: initial.copy_email ?? "",
    failure_alerts: initial.failure_alerts,
  });
  const [sending, setSending] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [saved, setSaved] = useState(false);

  const update = (next: Partial<typeof form>) => {
    setSaved(false);
    setForm((current) => ({ ...current, ...next }));
  };

  async function save(event: FormEvent) {
    event.preventDefault();
    setSending(true);
    setError(null);
    try {
      const response = await fetch("/api/internal/documents/notifications", {
        method: "PUT",
        headers: { "content-type": "application/json" },
        body: JSON.stringify({ ...form, copy_email: form.copy_email.trim() || null }),
      });
      if (!response.ok) {
        setError(((await response.json()) as ApiError).error.message);
        return;
      }
      setSaved(true);
    } catch {
      setError(t.common.serverUnreachableShort);
    } finally {
      setSending(false);
    }
  }

  return (
    <Card className="p-5 sm:p-6">
      <form onSubmit={save} className="flex flex-col gap-5" noValidate>
        <label className="flex items-start gap-3">
          <input
            type="checkbox"
            checked={form.invoice_copies}
            onChange={(e) => update({ invoice_copies: e.target.checked })}
            className="mt-0.5 h-4 w-4 accent-[rgb(57_135_229)]"
          />
          <span>
            <span className="block text-sm font-medium">{m.copies}</span>
            <span className="mt-1 block text-[13px] text-muted">{m.copiesHelp}</span>
          </span>
        </label>
        <label className="flex items-start gap-3">
          <input
            type="checkbox"
            checked={form.failure_alerts}
            onChange={(e) => update({ failure_alerts: e.target.checked })}
            className="mt-0.5 h-4 w-4 accent-[rgb(57_135_229)]"
          />
          <span>
            <span className="block text-sm font-medium">{m.alerts}</span>
            <span className="mt-1 block text-[13px] text-muted">{m.alertsHelp}</span>
          </span>
        </label>
        <div className="sm:max-w-md">
          <Label htmlFor="notifications-email">
            {m.email}
            <span className="ml-1.5 font-normal text-subtle">{m.emailHint(accountEmail)}</span>
          </Label>
          <Input
            id="notifications-email"
            type="email"
            inputMode="email"
            className="mt-2"
            placeholder={accountEmail}
            value={form.copy_email}
            maxLength={254}
            onChange={(e) => update({ copy_email: e.target.value })}
          />
        </div>
        <p className="text-xs text-subtle">{m.liveOnly}</p>
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center">
          <Button type="submit" disabled={sending} className="self-start">
            {sending && <Loader2 className="h-4 w-4 animate-spin" />}
            {t.common.save}
          </Button>
          {saved && (
            <p className="flex items-center gap-1.5 text-[13px] text-muted" role="status">
              <CheckCircle2 className="h-4 w-4 text-good" aria-hidden />
              {m.saved}
            </p>
          )}
          {error && (
            <p className="text-[13px] text-critical" role="alert">
              {error}
            </p>
          )}
        </div>
      </form>
    </Card>
  );
}
