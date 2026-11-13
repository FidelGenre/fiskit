"use client";

import { useEffect, useState, type FormEvent } from "react";
import { createPortal } from "react-dom";
import { useRouter } from "next/navigation";
import { CheckCircle2, Download, FileMinus2, Loader2, X } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Input, Label } from "@/components/ui/input";
import { useMessages } from "@/components/i18n/i18n-provider";
import type { ApiError, Environment } from "@/lib/types";
import { cn } from "@/lib/utils";

type Choice = "cancel" | "partial" | "debit";

function newKey() {
  return typeof crypto !== "undefined" && "randomUUID" in crypto ? `note-${crypto.randomUUID()}` : `note-${Date.now()}-${Math.random().toString(36).slice(2)}`;
}

/** "1.234,50", "1234.5" or "1234,5" → 1234.5; NaN if it is not a number. */
function parseAmount(text: string) {
  const clean = text.trim().replace(/\s|\$/g, "");
  const normalized = clean.includes(",") ? clean.replace(/\./g, "").replace(",", ".") : clean;
  return /^\d+(\.\d{1,2})?$/.test(normalized) ? Number(normalized) : NaN;
}

/**
 * "Cancel / adjust" on an authorized invoice: a credit note for all of it (it cancels the invoice), a partial
 * credit note for a discount or a return, or a debit note for a surcharge. ARCA gets it associated to the invoice.
 */
export function NoteButton({
  invoiceId,
  environment,
  voucher,
  total,
  totalLabel,
  customerEmail,
}: {
  invoiceId: string;
  environment: Environment;
  voucher: string;
  total: number;
  totalLabel: string;
  customerEmail: string | null;
}) {
  const { t } = useMessages();
  const m = t.invoices.note;
  const router = useRouter();
  const [open, setOpen] = useState(false);
  const [choice, setChoice] = useState<Choice>("cancel");
  const [amount, setAmount] = useState("");
  const [description, setDescription] = useState("");
  const [emailCustomer, setEmailCustomer] = useState(true);
  const [sending, setSending] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [done, setDone] = useState<{ id: string; voucher: string; cae: string } | null>(null);
  const [key, setKey] = useState(newKey);

  useEffect(() => {
    if (!open) return;
    const onKey = (event: KeyboardEvent) => event.key === "Escape" && !sending && close();
    window.addEventListener("keydown", onKey);
    const overflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    return () => {
      window.removeEventListener("keydown", onKey);
      document.body.style.overflow = overflow;
    };
  });

  function close() {
    setOpen(false);
    setError(null);
    if (done) {
      setDone(null);
      setChoice("cancel");
      setAmount("");
      setDescription("");
      setKey(newKey());
      router.refresh();
    }
  }

  async function submit(event: FormEvent) {
    event.preventDefault();
    const value = parseAmount(amount);
    if (choice !== "cancel" && (!Number.isFinite(value) || value <= 0)) {
      setError(m.errors.amount);
      return;
    }
    if (choice === "partial" && value > total) {
      setError(m.errors.overTotal);
      return;
    }
    setSending(true);
    setError(null);
    try {
      const response = await fetch(`/api/internal/dashboard/invoices/${invoiceId}/notes?environment=${environment}`, {
        method: "POST",
        headers: { "content-type": "application/json", "idempotency-key": key },
        body: JSON.stringify({
          kind: choice === "debit" ? "debit" : "credit",
          amount: choice === "cancel" ? null : value,
          description: description.trim() || null,
          email_customer: emailCustomer,
        }),
      });
      const body = await response.json();
      if (response.status === 200) {
        const note = body as { id: string; voucher_type: string; point_of_sale: number; number: number; cae: string };
        const letter = note.voucher_type.slice(-1).toUpperCase();
        const kind = note.voucher_type.startsWith("debit") ? t.invoices.kinds.debit_note : t.invoices.kinds.credit_note;
        setDone({
          id: note.id,
          voucher: `${kind} ${letter} ${String(note.point_of_sale).padStart(4, "0")}-${String(note.number).padStart(8, "0")}`,
          cae: note.cae,
        });
      } else if (response.status === 202) {
        setError(m.pending);
      } else {
        const failure = (body as ApiError).error as ApiError["error"] & { authority_errors?: { code: number; message: string }[] };
        const reasons = (failure.authority_errors ?? []).map((reason) => `${reason.code}: ${reason.message}`).join(" · ");
        setError(reasons ? `${failure.message} ${reasons}` : failure.message);
        // A rejected note can be fixed and sent again: that is a new note
        if (failure.code === "invoice_rejected") setKey(newKey());
      }
    } catch {
      setError(t.common.serverUnreachableShort);
    } finally {
      setSending(false);
    }
  }

  const options: { value: Choice; title: string; help: string }[] = [
    { value: "cancel", title: m.cancel, help: m.cancelHelp(totalLabel) },
    { value: "partial", title: m.partial, help: m.partialHelp },
    { value: "debit", title: m.debit, help: m.debitHelp },
  ];

  return (
    <>
      <button
        type="button"
        onClick={() => setOpen(true)}
        aria-label={m.open(voucher)}
        title={m.button}
        className="inline-flex h-7 w-7 items-center justify-center rounded-md border border-border text-muted transition-colors hover:border-border-strong hover:text-foreground"
      >
        <FileMinus2 className="h-3.5 w-3.5" aria-hidden />
      </button>

      {open &&
        createPortal(
          <div
            className="fixed inset-0 z-50 grid place-items-center overflow-y-auto bg-background/60 px-4 py-6 backdrop-blur-sm"
            onMouseDown={(event) => event.target === event.currentTarget && !sending && close()}
          >
            <div role="dialog" aria-modal="true" aria-labelledby={`note-${invoiceId}`} className="w-full max-w-lg whitespace-normal rounded-xl border border-border bg-surface p-5 text-left shadow-2xl sm:p-6">
              <div className="flex items-start justify-between gap-4">
                <div>
                  <h2 id={`note-${invoiceId}`} className="text-base font-semibold">
                    {m.title}
                  </h2>
                  <p className="mt-1 font-mono text-[13px] text-muted">
                    {voucher} · {totalLabel}
                  </p>
                </div>
                <button type="button" onClick={close} disabled={sending} aria-label={t.common.close} className="rounded-md p-1 text-muted hover:text-foreground">
                  <X className="h-4 w-4" aria-hidden />
                </button>
              </div>

              {done ? (
                <div className="mt-5 flex flex-col gap-4" role="status">
                  <p className="flex items-start gap-2 text-sm">
                    <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-good" aria-hidden />
                    <span>
                      {m.issued(done.voucher)}
                      <span className="mt-0.5 block font-mono text-xs text-muted">CAE {done.cae}</span>
                    </span>
                  </p>
                  <div className="flex justify-end gap-2">
                    <a
                      href={`/api/internal/documents/invoices/${done.id}/pdf?environment=${environment}`}
                      target="_blank"
                      rel="noopener"
                      className="inline-flex h-9 items-center gap-2 rounded-md border border-border px-4 text-sm text-foreground hover:border-border-strong"
                    >
                      <Download className="h-4 w-4" aria-hidden />
                      PDF
                    </a>
                    <Button type="button" variant="secondary" onClick={close}>
                      {t.common.close}
                    </Button>
                  </div>
                </div>
              ) : (
                <form onSubmit={submit} noValidate className="mt-5 flex flex-col gap-4">
                  <fieldset className="flex flex-col gap-2">
                    <legend className="sr-only">{m.title}</legend>
                    {options.map((option) => (
                      <label
                        key={option.value}
                        className={cn(
                          "flex cursor-pointer items-start gap-3 rounded-lg border px-3.5 py-3 transition-colors",
                          choice === option.value ? "border-border-strong bg-surface-raised" : "border-border hover:border-border-strong",
                        )}
                      >
                        <input
                          type="radio"
                          name={`note-kind-${invoiceId}`}
                          className="mt-0.5 h-4 w-4 accent-[var(--color-accent)]"
                          checked={choice === option.value}
                          onChange={() => {
                            setChoice(option.value);
                            setError(null);
                          }}
                        />
                        <span>
                          <span className="block text-sm font-medium">{option.title}</span>
                          <span className="mt-0.5 block text-xs text-muted">{option.help}</span>
                        </span>
                      </label>
                    ))}
                  </fieldset>

                  {choice !== "cancel" && (
                    <div className="sm:max-w-[14rem]">
                      <Label htmlFor={`note-amount-${invoiceId}`}>{m.amount}</Label>
                      <Input
                        id={`note-amount-${invoiceId}`}
                        inputMode="decimal"
                        placeholder="0,00"
                        className="mt-2 text-right"
                        value={amount}
                        onChange={(e) => setAmount(e.target.value)}
                      />
                    </div>
                  )}
                  <div>
                    <Label htmlFor={`note-description-${invoiceId}`}>{m.description}</Label>
                    <Input
                      id={`note-description-${invoiceId}`}
                      className="mt-2"
                      maxLength={300}
                      placeholder={choice === "cancel" ? m.descriptionCancel : choice === "partial" ? m.descriptionPartial : m.descriptionDebit}
                      value={description}
                      onChange={(e) => setDescription(e.target.value)}
                    />
                  </div>
                  {customerEmail && (
                    <label className="flex cursor-pointer items-start gap-3 text-[13px]">
                      <input type="checkbox" className="mt-0.5 h-4 w-4 accent-[var(--color-accent)]" checked={emailCustomer} onChange={(e) => setEmailCustomer(e.target.checked)} />
                      {m.emailCustomer(customerEmail)}
                    </label>
                  )}
                  {choice === "cancel" && <p className="text-xs text-subtle">{m.cancelNotice}</p>}
                  {error && (
                    <p className="text-[13px] text-critical" role="alert">
                      {error}
                    </p>
                  )}
                  <div className="flex justify-end gap-2">
                    <Button type="button" variant="ghost" onClick={close} disabled={sending}>
                      {t.common.cancel}
                    </Button>
                    <Button type="submit" variant={choice === "cancel" ? "danger" : "primary"} disabled={sending}>
                      {sending && <Loader2 className="h-4 w-4 animate-spin" aria-hidden />}
                      {choice === "debit" ? m.submitDebit : m.submitCredit}
                    </Button>
                  </div>
                </form>
              )}
            </div>
          </div>,
          document.body,
        )}
    </>
  );
}
