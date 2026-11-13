"use client";

import { useEffect, useState, type FormEvent } from "react";
import { createPortal } from "react-dom";
import { useRouter } from "next/navigation";
import { Loader2, Pencil, X } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Input, Label } from "@/components/ui/input";
import { useMessages } from "@/components/i18n/i18n-provider";
import type { ApiError, Customer, Environment } from "@/lib/types";

/** Corrects a customer's name, email or address; used on the next invoices and payment reminders. */
export function CustomerEditButton({ customer, environment }: { customer: Customer; environment: Environment }) {
  const { t } = useMessages();
  const c = t.customers;
  const router = useRouter();
  const [open, setOpen] = useState(false);
  const [name, setName] = useState(customer.name ?? "");
  const [email, setEmail] = useState(customer.email ?? "");
  const [address, setAddress] = useState(customer.address ?? "");
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const id = `customer-${customer.document_type}-${customer.document_number}`;

  useEffect(() => {
    if (!open) return;
    const onKey = (event: KeyboardEvent) => event.key === "Escape" && setOpen(false);
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [open]);

  async function save(event: FormEvent) {
    event.preventDefault();
    setSaving(true);
    setError(null);
    try {
      const response = await fetch(
        `/api/internal/dashboard/customers/${customer.document_type}/${customer.document_number}?environment=${environment}`,
        {
          method: "PUT",
          headers: { "content-type": "application/json" },
          body: JSON.stringify({ name: name.trim() || null, email: email.trim() || null, address: address.trim() || null }),
        },
      );
      if (!response.ok) {
        const failure = (await response.json().catch(() => null)) as ApiError | null;
        setError(failure?.error.message ?? t.common.serverUnreachableShort);
        return;
      }
      setOpen(false);
      router.refresh();
    } catch {
      setError(t.common.serverUnreachableShort);
    } finally {
      setSaving(false);
    }
  }

  return (
    <>
      <button
        type="button"
        onClick={() => setOpen(true)}
        aria-label={`${c.edit} ${customer.name ?? customer.document_number}`}
        className="inline-flex h-7 items-center gap-1.5 rounded-md border border-border px-2.5 text-xs text-muted transition-colors hover:border-border-strong hover:text-foreground"
      >
        <Pencil className="h-3.5 w-3.5" aria-hidden />
        {c.edit}
      </button>
      {open &&
        createPortal(
          <div
            className="fixed inset-0 z-50 grid place-items-center bg-background/60 px-4 backdrop-blur-sm"
            onMouseDown={(event) => event.target === event.currentTarget && setOpen(false)}
          >
            <div role="dialog" aria-modal="true" aria-labelledby={id} className="w-full max-w-md rounded-xl border border-border bg-surface p-5 text-left shadow-2xl sm:p-6">
              <div className="flex items-start justify-between gap-4">
                <div>
                  <h2 id={id} className="text-base font-semibold">
                    {c.editTitle}
                  </h2>
                  <p className="mt-1 font-mono text-[13px] uppercase text-muted">
                    {customer.document_type} {customer.document_number}
                  </p>
                </div>
                <button type="button" onClick={() => setOpen(false)} aria-label={t.common.close} className="rounded-md p-1 text-muted hover:text-foreground">
                  <X className="h-4 w-4" aria-hidden />
                </button>
              </div>
              <form onSubmit={save} noValidate className="mt-5 flex flex-col gap-4">
                <div>
                  <Label htmlFor={`${id}-name`}>{c.name}</Label>
                  <Input id={`${id}-name`} className="mt-2" maxLength={200} value={name} onChange={(e) => setName(e.target.value)} />
                </div>
                <div>
                  <Label htmlFor={`${id}-email`}>{c.email}</Label>
                  <Input
                    id={`${id}-email`}
                    type="email"
                    inputMode="email"
                    className="mt-2"
                    maxLength={254}
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                  />
                </div>
                <div>
                  <Label htmlFor={`${id}-address`}>{c.address}</Label>
                  <Input id={`${id}-address`} className="mt-2" maxLength={300} value={address} onChange={(e) => setAddress(e.target.value)} />
                </div>
                <p className="text-xs text-subtle">{c.editHelp}</p>
                {error && (
                  <p className="text-[13px] text-critical" role="alert">
                    {error}
                  </p>
                )}
                <div className="flex justify-end gap-2">
                  <Button type="button" variant="ghost" onClick={() => setOpen(false)}>
                    {t.common.cancel}
                  </Button>
                  <Button type="submit" disabled={saving}>
                    {saving && <Loader2 className="h-4 w-4 animate-spin" aria-hidden />}
                    {c.save}
                  </Button>
                </div>
              </form>
            </div>
          </div>,
          document.body,
        )}
    </>
  );
}
