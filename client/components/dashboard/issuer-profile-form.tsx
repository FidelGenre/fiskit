"use client";

import { useState, type FormEvent } from "react";
import { CheckCircle2, Loader2, Sparkles } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import { Input, Label } from "@/components/ui/input";
import { useMessages } from "@/components/i18n/i18n-provider";
import type { ApiError, IssuerProfile, IssuerVatCondition } from "@/lib/types";

type Taxpayer = {
  name: string | null;
  vat_condition: "registered" | "monotributo" | "exempt" | "not_registered";
  address: { street: string | null; city: string | null; province: string | null } | null;
};

const CONDITIONS: IssuerVatCondition[] = ["monotributo", "registered", "exempt"];

/** The company's data printed on every invoice PDF, as registered with ARCA. */
export function IssuerProfileForm({ initial, cuit }: { initial: IssuerProfile; cuit: string | null }) {
  const { t } = useMessages();
  const m = t.issuerProfile;
  const [form, setForm] = useState({
    legal_name: initial.legal_name ?? "",
    trade_name: initial.trade_name ?? "",
    address: initial.address ?? "",
    vat_condition: initial.vat_condition ?? "monotributo",
    gross_income: initial.gross_income ?? "",
    activity_start: initial.activity_start ?? "",
  });
  const [sending, setSending] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [saved, setSaved] = useState(false);

  const set = (field: keyof typeof form) => (value: string) => {
    setSaved(false);
    setForm((current) => ({ ...current, [field]: value }));
  };
  const incomplete = !form.legal_name.trim() || !form.address.trim();
  const [filling, setFilling] = useState(false);
  const [filled, setFilled] = useState(false);

  /** Fills the form with what ARCA has for the company's CUIT; the person reviews it and saves. */
  async function fillFromRegistry() {
    if (!cuit) return;
    setFilling(true);
    setError(null);
    try {
      const response = await fetch(`/api/internal/documents/taxpayers/${cuit.replace(/\D/g, "")}`);
      const data = await response.json();
      if (!response.ok) {
        setError((data as ApiError).error.message);
        return;
      }
      const taxpayer = data as Taxpayer;
      const address = [taxpayer.address?.street, taxpayer.address?.city, taxpayer.address?.province]
        .filter(Boolean)
        .join(", ");
      setForm((current) => ({
        ...current,
        legal_name: taxpayer.name ?? current.legal_name,
        address: address || current.address,
        vat_condition: taxpayer.vat_condition === "not_registered" ? current.vat_condition : taxpayer.vat_condition,
      }));
      setSaved(false);
      setFilled(true);
    } catch {
      setError(t.common.serverUnreachableShort);
    } finally {
      setFilling(false);
    }
  }

  async function save(event: FormEvent) {
    event.preventDefault();
    setSending(true);
    setError(null);
    try {
      const response = await fetch("/api/internal/documents/issuer-profile", {
        method: "PUT",
        headers: { "content-type": "application/json" },
        body: JSON.stringify({ ...form, activity_start: form.activity_start || null }),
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
      {cuit && (
        <div className="mb-5 flex flex-col gap-2 border-b border-border pb-5 sm:flex-row sm:items-center sm:justify-between">
          <p className="text-[13px] text-muted">{filled ? m.filled : m.fillHelp}</p>
          <Button type="button" variant="secondary" size="sm" onClick={fillFromRegistry} disabled={filling} className="shrink-0">
            {filling ? <Loader2 className="h-3.5 w-3.5 animate-spin" /> : <Sparkles className="h-3.5 w-3.5" />}
            {m.fill}
          </Button>
        </div>
      )}
      <form onSubmit={save} className="grid gap-4 sm:grid-cols-2" noValidate>
        <Field id="issuer-legal-name" label={m.legalName} hint={m.legalNameHint}>
          <Input id="issuer-legal-name" value={form.legal_name} maxLength={200} autoComplete="organization"
            onChange={(e) => set("legal_name")(e.target.value)} />
        </Field>
        <Field id="issuer-trade-name" label={m.tradeName} hint={m.optional}>
          <Input id="issuer-trade-name" value={form.trade_name} maxLength={200}
            onChange={(e) => set("trade_name")(e.target.value)} />
        </Field>
        <Field id="issuer-address" label={m.address} hint={m.addressHint} wide>
          <Input id="issuer-address" value={form.address} maxLength={300} autoComplete="street-address"
            onChange={(e) => set("address")(e.target.value)} />
        </Field>
        <Field id="issuer-vat" label={m.vatCondition}>
          <select
            id="issuer-vat"
            value={form.vat_condition}
            onChange={(e) => set("vat_condition")(e.target.value)}
            className="h-9 w-full rounded-md border border-border bg-background px-3 text-sm text-foreground"
          >
            {CONDITIONS.map((condition) => (
              <option key={condition} value={condition}>
                {m.vatOptions[condition]}
              </option>
            ))}
          </select>
        </Field>
        <Field id="issuer-gross-income" label={m.grossIncome} hint={m.optional}>
          <Input id="issuer-gross-income" value={form.gross_income} maxLength={50} className="font-mono"
            onChange={(e) => set("gross_income")(e.target.value)} />
        </Field>
        <Field id="issuer-activity-start" label={m.activityStart} hint={m.optional}>
          <Input id="issuer-activity-start" type="date" value={form.activity_start}
            onChange={(e) => set("activity_start")(e.target.value)} />
        </Field>

        <div className="flex flex-col gap-3 sm:col-span-2 sm:flex-row sm:items-center">
          <Button type="submit" disabled={incomplete || sending}>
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

function Field({ id, label, hint, wide, children }: {
  id: string;
  label: string;
  hint?: string;
  wide?: boolean;
  children: React.ReactNode;
}) {
  return (
    <div className={wide ? "sm:col-span-2" : undefined}>
      <Label htmlFor={id}>
        {label}
        {hint && <span className="ml-1.5 font-normal text-subtle">{hint}</span>}
      </Label>
      <div className="mt-2">{children}</div>
    </div>
  );
}
