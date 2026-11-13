"use client";

import { useState, type FormEvent } from "react";
import { CheckCircle2, Loader2 } from "lucide-react";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import { Label } from "@/components/ui/input";
import { useMessages } from "@/components/i18n/i18n-provider";
import type { ApiError, Environment, PaymentIntegration } from "@/lib/types";
import { formatDate } from "@/lib/utils";

const RATES = ["21", "10.5", "27", "5", "2.5", "0"];
const SELECT = "mt-2 h-9 w-full rounded-md border border-border bg-background px-3 text-sm text-foreground";

/** Connect the company's Mercado Pago account and choose how its payments are invoiced. */
export function MercadoPagoIntegration({
  initial,
  environment,
  hasPointOfSale,
}: {
  initial: PaymentIntegration;
  environment: Environment;
  hasPointOfSale: boolean;
}) {
  const { t, locale } = useMessages();
  const m = t.integrations.mercadopago;
  const [status, setStatus] = useState(initial);
  const [form, setForm] = useState({
    // Always the one chosen at the top of the dashboard; it is stored when saving or connecting
    environment: environment,
    voucher_type: initial.voucher_type ?? "invoice_c",
    vat_rate: initial.vat_rate ?? "21",
    concept: initial.concept ?? "products",
    enabled: initial.connected ? initial.enabled : true,
    skip_transfers: initial.skip_transfers ?? true,
  });
  const [busy, setBusy] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  async function call<T>(action: string, path: string, method: "POST" | "PUT", body?: unknown): Promise<T | null> {
    setBusy(action);
    setError(null);
    setNotice(null);
    try {
      const response = await fetch(`/api/internal/integrations/mercadopago${path}`, {
        method,
        headers: body === undefined ? undefined : { "content-type": "application/json" },
        body: body === undefined ? undefined : JSON.stringify(body),
      });
      const data = await response.json();
      if (!response.ok) {
        setError((data as ApiError).error.message);
        return null;
      }
      return data as T;
    } catch {
      setError(t.common.serverUnreachableShort);
      return null;
    } finally {
      setBusy(null);
    }
  }

  async function connect() {
    const result = await call<{ url: string }>("connect", "/authorize", "POST", { environment });
    if (result) {
      setBusy("connect");
      window.location.href = result.url;
    }
  }

  async function save(event: FormEvent) {
    event.preventDefault();
    const next = await call<PaymentIntegration>("save", "/settings", "PUT", {
      ...form,
      vat_rate: form.voucher_type === "invoice_b" ? form.vat_rate : null,
    });
    if (next) {
      setStatus(next);
      setNotice(m.saved);
    }
  }

  async function disconnect() {
    if (!window.confirm(m.disconnectConfirm)) return;
    const next = await call<PaymentIntegration>("disconnect", "/disconnect", "POST");
    if (next) setStatus(next);
  }

  return (
    <Card className="p-5 sm:p-6">
      <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
        <div className="flex items-start gap-3">
          <span className="grid h-10 w-10 shrink-0 place-items-center rounded-lg bg-[#00b1ea] text-sm font-bold text-white" aria-hidden>
            MP
          </span>
          <div>
            <h2 className="flex flex-wrap items-center gap-2 text-base font-semibold">
              {m.name}
              {status.connected && (
                <Badge tone="good">{m.connected(status.account_id ?? "")}</Badge>
              )}
              {status.connected && status.environment && (
                <Badge tone={status.environment === "live" ? "good" : "warning"}>
                  {status.environment === "live" ? t.integrations.invoicingLive : t.integrations.invoicingTest}
                </Badge>
              )}
            </h2>
            <p className="mt-1 max-w-2xl text-[13px] leading-relaxed text-muted">{m.pitch}</p>
            <p className="mt-2 max-w-2xl text-[12px] leading-relaxed text-subtle">{m.storeWarning}</p>
            {status.connected && status.connected_at && (
              <p className="mt-1 text-xs text-subtle">{m.since(formatDate(status.connected_at, locale))}</p>
            )}
          </div>
        </div>
        {!status.connected && (
          <Button type="button" onClick={connect} disabled={!status.available || busy !== null} className="shrink-0">
            {busy === "connect" && <Loader2 className="h-4 w-4 animate-spin" />}
            {busy === "connect" ? m.connecting : m.connect}
          </Button>
        )}
      </div>

      {!status.available && !status.connected && (
        <p className="mt-4 text-[13px] text-muted">{m.unavailable}</p>
      )}

      {status.connected && (
        <form onSubmit={save} className="mt-6 grid gap-4 border-t border-border pt-6 sm:grid-cols-2" noValidate>
          <div>
            <Label htmlFor="mp-voucher">{m.voucherType}</Label>
            <select id="mp-voucher" className={SELECT} value={form.voucher_type}
              onChange={(e) => setForm({ ...form, voucher_type: e.target.value as "invoice_b" | "invoice_c" })}>
              <option value="invoice_c">{m.invoiceC}</option>
              <option value="invoice_b">{m.invoiceB}</option>
            </select>
          </div>
          {form.voucher_type === "invoice_b" ? (
            <div>
              <Label htmlFor="mp-rate">{m.vatRate}</Label>
              <select id="mp-rate" className={SELECT} value={form.vat_rate}
                onChange={(e) => setForm({ ...form, vat_rate: e.target.value })}>
                {RATES.map((rate) => (
                  <option key={rate} value={rate}>{rate}%</option>
                ))}
              </select>
            </div>
          ) : (
            <div className="hidden sm:block" />
          )}
          <div>
            <Label htmlFor="mp-concept">{m.concept}</Label>
            <select id="mp-concept" className={SELECT} value={form.concept}
              onChange={(e) => setForm({ ...form, concept: e.target.value as "products" | "services" })}>
              <option value="products">{m.products}</option>
              <option value="services">{m.services}</option>
            </select>
          </div>
          <div>
            <p className="text-[13px] font-medium">{m.environment}</p>
            <p className="mt-2 flex h-9 items-center">
              <Badge tone={form.environment === "live" ? "good" : "warning"}>
                {form.environment === "live" ? m.environmentLive : m.environmentTest}
              </Badge>
            </p>
            <p className="mt-1 text-xs text-subtle">{t.integrations.environmentFromTop}</p>
          </div>
          {status.connected && status.environment && status.environment !== form.environment && (
            <p className="rounded-md border border-warning/30 bg-warning/[0.07] px-3 py-2 text-[13px] sm:col-span-2">
              {t.integrations.environmentChange(
                status.environment === "live" ? m.environmentLive : m.environmentTest,
                form.environment === "live" ? m.environmentLive : m.environmentTest,
              )}
            </p>
          )}
          <label className="flex items-center gap-2 text-sm sm:col-span-2">
            <input type="checkbox" checked={form.enabled} onChange={(e) => setForm({ ...form, enabled: e.target.checked })}
              className="h-4 w-4 accent-[rgb(57_135_229)]" />
            {m.enabled}
          </label>
          <label className="flex items-center gap-2 text-sm sm:col-span-2">
            <input type="checkbox" checked={form.skip_transfers}
              onChange={(e) => setForm({ ...form, skip_transfers: e.target.checked })}
              className="h-4 w-4 accent-[rgb(57_135_229)]" />
            {m.skipTransfers}
          </label>
          <p className="text-xs text-subtle sm:col-span-2">{m.howItWorks}</p>
          {!hasPointOfSale && <p className="text-[13px] text-warning sm:col-span-2">{m.needsPointOfSale}</p>}
          <div className="flex flex-wrap items-center gap-2 sm:col-span-2">
            <Button type="submit" disabled={busy !== null}>
              {busy === "save" && <Loader2 className="h-4 w-4 animate-spin" />}
              {t.common.save}
            </Button>
            <Button type="button" variant="danger" onClick={disconnect} disabled={busy !== null}>
              {busy === "disconnect" && <Loader2 className="h-4 w-4 animate-spin" />}
              {m.disconnect}
            </Button>
            {notice && (
              <span className="flex items-center gap-1.5 text-[13px] text-muted" role="status">
                <CheckCircle2 className="h-4 w-4 text-good" aria-hidden />
                {notice}
              </span>
            )}
          </div>
        </form>
      )}

      {error && (
        <p className="mt-4 text-[13px] text-critical" role="alert">
          {error}
        </p>
      )}
    </Card>
  );
}
