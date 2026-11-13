"use client";

import { useState, useTransition } from "react";
import { useRouter } from "next/navigation";
import { BellRing, Check, Loader2, Undo2 } from "lucide-react";
import { Badge } from "@/components/ui/badge";
import { useMessages } from "@/components/i18n/i18n-provider";
import type { ApiError, Environment, InvoiceCollection } from "@/lib/types";

const ACTION =
  "inline-flex h-7 items-center gap-1.5 rounded-md border border-border px-2 text-xs text-muted transition-colors hover:border-border-strong hover:text-foreground disabled:pointer-events-none disabled:opacity-50";

/**
 * The payment of one invoice in the list: unpaid, overdue or paid, with the buttons to mark it paid and to
 * remind the customer. Invoices not followed get a small button to start following them.
 */
export function CollectionCell({
  invoiceId,
  environment,
  collection,
  overdue,
  dueLabel,
  paidLabel,
  hasEmail,
  voucher,
}: {
  invoiceId: string;
  environment: Environment;
  collection: InvoiceCollection | null;
  overdue: boolean;
  /** The due date already formatted; null if there is none. */
  dueLabel: string | null;
  paidLabel: string | null;
  hasEmail: boolean;
  voucher: string;
}) {
  const { t } = useMessages();
  const m = t.invoices.collection;
  const router = useRouter();
  const [busy, setBusy] = useState<string | null>(null);
  const [, startTransition] = useTransition();
  const [notice, setNotice] = useState<{ tone: "good" | "critical"; text: string } | null>(null);

  async function call(action: "collection" | "paid" | "remind", body?: unknown) {
    setBusy(action);
    setNotice(null);
    try {
      const response = await fetch(`/api/internal/dashboard/invoices/${invoiceId}/${action}?environment=${environment}`, {
        method: "POST",
        headers: body === undefined ? undefined : { "content-type": "application/json" },
        body: body === undefined ? undefined : JSON.stringify(body),
      });
      if (!response.ok) {
        const failure = (await response.json().catch(() => null)) as ApiError | null;
        setNotice({ tone: "critical", text: failure?.error.message ?? t.common.serverUnreachableShort });
        return;
      }
      if (action === "remind") {
        const { email } = (await response.json()) as { email: string };
        setNotice({ tone: "good", text: m.reminderSent(email) });
      }
      startTransition(() => router.refresh());
    } catch {
      setNotice({ tone: "critical", text: t.common.serverUnreachableShort });
    } finally {
      setBusy(null);
    }
  }

  const spinner = <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden />;

  if (!collection) {
    return (
      <div className="flex flex-col items-start gap-1">
        <button
          type="button"
          className="inline-flex items-center gap-1 text-xs text-subtle underline-offset-4 hover:text-foreground hover:underline disabled:opacity-50"
          title={m.followTitle}
          disabled={busy !== null}
          onClick={() => call("collection", { due_date: null, auto_remind: false })}
        >
          {busy === "collection" && spinner}
          {m.follow}
        </button>
        {notice && <p className="max-w-[220px] whitespace-normal text-xs text-critical">{notice.text}</p>}
      </div>
    );
  }

  if (collection.paid_at) {
    return (
      <div className="flex flex-col items-start gap-1">
        <Badge tone="good">{m.paid}</Badge>
        {paidLabel && <p className="text-xs text-subtle">{m.paidOn(paidLabel)}</p>}
        <button type="button" className="inline-flex items-center gap-1 text-xs text-subtle hover:text-foreground" disabled={busy !== null} onClick={() => call("paid", { paid: false })}>
          {busy === "paid" ? spinner : <Undo2 className="h-3 w-3" aria-hidden />}
          {m.markUnpaid}
        </button>
        {notice && <p className="max-w-[220px] whitespace-normal text-xs text-critical">{notice.text}</p>}
      </div>
    );
  }

  return (
    <div className="flex flex-col items-start gap-1.5">
      <Badge tone={overdue ? "critical" : "warning"}>{overdue ? m.overdue : m.unpaid}</Badge>
      {(dueLabel || collection.reminders_sent > 0 || collection.auto_remind) && (
        <p className="text-xs text-subtle">
          {[dueLabel && m.due(dueLabel), collection.reminders_sent > 0 && m.reminders(collection.reminders_sent), collection.auto_remind && collection.reminders_sent === 0 && m.autoRemind]
            .filter(Boolean)
            .join(" · ")}
        </p>
      )}
      <div className="flex gap-1.5">
        <button type="button" className={ACTION} disabled={busy !== null} onClick={() => call("paid", { paid: true })}>
          {busy === "paid" ? spinner : <Check className="h-3.5 w-3.5" aria-hidden />}
          {m.markPaid}
        </button>
        <button
          type="button"
          className={ACTION}
          disabled={busy !== null || !hasEmail}
          title={hasEmail ? m.remindTitle(voucher) : m.noEmail}
          aria-label={m.remindTitle(voucher)}
          onClick={() => call("remind")}
        >
          {busy === "remind" ? spinner : <BellRing className="h-3.5 w-3.5" aria-hidden />}
          {m.remind}
        </button>
      </div>
      {notice && (
        <p className={`max-w-[240px] whitespace-normal text-xs ${notice.tone === "good" ? "text-good" : "text-critical"}`} role="status">
          {notice.text}
        </p>
      )}
    </div>
  );
}
