"use client";

import { useState } from "react";
import { Check, Loader2, Mail } from "lucide-react";
import { useMessages } from "@/components/i18n/i18n-provider";
import type { ApiError, Environment } from "@/lib/types";

/** Emails the voucher PDF to an address the user types. */
export function EmailInvoiceButton({ invoiceId, environment, label }: { invoiceId: string; environment: Environment; label: string }) {
  const { t } = useMessages();
  const m = t.invoices.email;
  const [state, setState] = useState<"idle" | "sending" | "sent">("idle");

  async function send() {
    const email = window.prompt(m.prompt)?.trim();
    if (!email) return;
    setState("sending");
    try {
      const response = await fetch(`/api/internal/documents/invoices/${invoiceId}/email?environment=${environment}`, {
        method: "POST",
        headers: { "content-type": "application/json" },
        body: JSON.stringify({ email }),
      });
      if (!response.ok) {
        window.alert(((await response.json()) as ApiError).error.message);
        setState("idle");
        return;
      }
      setState("sent");
      setTimeout(() => setState("idle"), 4000);
    } catch {
      window.alert(t.common.serverUnreachableShort);
      setState("idle");
    }
  }

  return (
    <button
      type="button"
      onClick={send}
      disabled={state === "sending"}
      aria-label={label}
      title={state === "sent" ? m.sent : m.send}
      className="inline-flex h-7 w-7 items-center justify-center rounded-md border border-border text-muted transition-colors hover:border-border-strong hover:text-foreground disabled:opacity-60"
    >
      {state === "sending" ? (
        <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden />
      ) : state === "sent" ? (
        <Check className="h-3.5 w-3.5 text-good" aria-hidden />
      ) : (
        <Mail className="h-3.5 w-3.5" aria-hidden />
      )}
    </button>
  );
}
