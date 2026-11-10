"use client";

import { useEffect, useRef, useState, type FormEvent } from "react";
import { Check, Loader2, Mail, X } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Input, Label } from "@/components/ui/input";
import { useMessages } from "@/components/i18n/i18n-provider";
import type { ApiError, Environment } from "@/lib/types";

/** Opens a dialog to email the voucher PDF to an address the user types. */
export function EmailInvoiceButton({
  invoiceId,
  environment,
  label,
  voucher,
}: {
  invoiceId: string;
  environment: Environment;
  label: string;
  voucher: string;
}) {
  const { t } = useMessages();
  const m = t.invoices.email;
  const [open, setOpen] = useState(false);
  const [email, setEmail] = useState("");
  const [sending, setSending] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [sentTo, setSentTo] = useState<string | null>(null);
  const input = useRef<HTMLInputElement>(null);

  useEffect(() => {
    if (!open) return;
    input.current?.focus();
    const onKey = (event: KeyboardEvent) => event.key === "Escape" && close();
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [open]);

  function close() {
    setOpen(false);
    setError(null);
    setSentTo(null);
    setEmail("");
  }

  async function send(event: FormEvent) {
    event.preventDefault();
    setSending(true);
    setError(null);
    try {
      const response = await fetch(`/api/internal/documents/invoices/${invoiceId}/email?environment=${environment}`, {
        method: "POST",
        headers: { "content-type": "application/json" },
        body: JSON.stringify({ email: email.trim() }),
      });
      const body = await response.json();
      if (!response.ok) {
        setError((body as ApiError).error.message);
        return;
      }
      setSentTo((body as { email: string }).email);
    } catch {
      setError(t.common.serverUnreachableShort);
    } finally {
      setSending(false);
    }
  }

  const valid = /^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email.trim());

  return (
    <>
      <button
        type="button"
        onClick={() => setOpen(true)}
        aria-label={label}
        title={m.send}
        className="inline-flex h-7 w-7 items-center justify-center rounded-md border border-border text-muted transition-colors hover:border-border-strong hover:text-foreground"
      >
        <Mail className="h-3.5 w-3.5" aria-hidden />
      </button>

      {open && (
        <div
          className="fixed inset-0 z-50 grid place-items-center bg-background/60 px-4 backdrop-blur-sm"
          onMouseDown={(event) => event.target === event.currentTarget && close()}
        >
          <div
            role="dialog"
            aria-modal="true"
            aria-labelledby={`email-${invoiceId}-title`}
            className="w-full max-w-md whitespace-normal rounded-xl border border-border bg-surface p-5 text-left shadow-2xl sm:p-6"
          >
            <div className="flex items-start justify-between gap-4">
              <div>
                <h2 id={`email-${invoiceId}-title`} className="text-base font-semibold">
                  {m.title}
                </h2>
                <p className="mt-1 text-[13px] text-muted">{voucher}</p>
              </div>
              <button type="button" onClick={close} aria-label={t.common.close} className="rounded-md p-1 text-muted hover:text-foreground">
                <X className="h-4 w-4" aria-hidden />
              </button>
            </div>

            {sentTo ? (
              <div className="mt-5 flex flex-col gap-4">
                <p className="flex items-start gap-2 text-sm" role="status">
                  <Check className="mt-0.5 h-4 w-4 shrink-0 text-good" aria-hidden />
                  {m.sentTo(sentTo)}
                </p>
                <Button type="button" variant="secondary" onClick={close} className="self-end">
                  {t.common.close}
                </Button>
              </div>
            ) : (
              <form onSubmit={send} className="mt-5 flex flex-col gap-4" noValidate>
                <div>
                  <Label htmlFor={`email-${invoiceId}`}>{m.label}</Label>
                  <Input
                    ref={input}
                    id={`email-${invoiceId}`}
                    type="email"
                    inputMode="email"
                    autoComplete="email"
                    placeholder="cliente@ejemplo.com"
                    className="mt-2"
                    value={email}
                    maxLength={254}
                    onChange={(e) => setEmail(e.target.value)}
                  />
                  <p className="mt-2 text-xs text-subtle">{m.help}</p>
                </div>
                {error && (
                  <p className="text-[13px] text-critical" role="alert">
                    {error}
                  </p>
                )}
                <div className="flex justify-end gap-2">
                  <Button type="button" variant="ghost" onClick={close}>
                    {t.common.cancel}
                  </Button>
                  <Button type="submit" disabled={!valid || sending}>
                    {sending && <Loader2 className="h-4 w-4 animate-spin" />}
                    {m.send}
                  </Button>
                </div>
              </form>
            )}
          </div>
        </div>
      )}
    </>
  );
}
