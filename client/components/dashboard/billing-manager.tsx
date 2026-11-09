"use client";

import { useEffect, useState } from "react";
import { useRouter, useSearchParams } from "next/navigation";
import { Check, Info } from "lucide-react";
import { Card } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { useMessages } from "@/components/i18n/i18n-provider";
import { cn, formatDate } from "@/lib/utils";
import { CONTACT_EMAIL } from "@/lib/public-api";
import { PLANS, formatCount, formatPesos, type PlanCode } from "@/lib/plans";
import type { ApiError, BillingOverview } from "@/lib/types";

const CHOOSABLE: PlanCode[] = ["free", "starter", "pro"];
const ORDER: Record<PlanCode, number> = { free: 0, starter: 1, pro: 2, enterprise: 3 };

/**
 * Plan cards with what each change costs. Paying happens at Mercado Pago: this page only sends the person
 * there, and the plan changes when Mercado Pago confirms the payment to the backend.
 */
export function BillingManager({ initial }: { initial: BillingOverview }) {
  const { locale, t } = useMessages();
  const b = t.billing;
  const router = useRouter();
  const searchParams = useSearchParams();
  const [overview, setOverview] = useState(initial);
  const [selected, setSelected] = useState<PlanCode | null>(null);
  const [payerEmail, setPayerEmail] = useState("");
  const [working, setWorking] = useState(false);
  const [error, setError] = useState<string | null>(null);
  // Back from Mercado Pago: the notification may take a few seconds
  const returned = searchParams.has("preapproval_id") || searchParams.has("payment_id") || searchParams.has("status");

  useEffect(() => {
    if (!returned) return;
    const timers = [3000, 8000].map((delay) =>
      setTimeout(async () => {
        const response = await fetch("/api/internal/billing");
        if (response.ok) setOverview((await response.json()) as BillingOverview);
      }, delay),
    );
    return () => timers.forEach(clearTimeout);
  }, [returned]);

  const name = (code: PlanCode) => t.marketing.pricing.plans[code].name;
  const price = (code: PlanCode) => formatPesos(overview.prices[code] ?? 0, locale);
  const periodEnd = formatDate(overview.current_period_end, locale);
  // A cancelled subscription keeps its period but cannot be resumed: choosing a plan subscribes again
  const subscribed =
    overview.current_period_end !== null && overview.plan !== "free" && overview.plan_at_period_end !== "free";

  function summary(target: PlanCode) {
    if (target === overview.plan && overview.plan_at_period_end) return b.keepSummary;
    if (target === "free") return b.cancelSummary(periodEnd);
    if (!subscribed) return b.subscribeSummary(price(target));
    if (ORDER[target] < ORDER[overview.plan]) return b.downgradeSummary(name(target), periodEnd);
    const charge = overview.upgrade_charges[target] ?? 0;
    return charge < 100 ? b.upgradeFree : b.upgradeSummary(formatPesos(charge, locale), periodEnd, price(target));
  }

  async function change(target: PlanCode) {
    setWorking(true);
    setError(null);
    try {
      const response = await fetch("/api/internal/billing/plan", {
        method: "POST",
        headers: { "content-type": "application/json" },
        body: JSON.stringify({ plan: target, payer_email: payerEmail.trim() || null }),
      });
      const body = (await response.json()) as { checkout_url: string | null } | ApiError;
      if (!response.ok) {
        setError((body as ApiError).error?.message ?? b.loadError);
        return;
      }
      const url = (body as { checkout_url: string | null }).checkout_url;
      if (url) {
        window.location.assign(url);
        return;
      }
      setSelected(null);
      const refreshed = await fetch("/api/internal/billing");
      if (refreshed.ok) setOverview((await refreshed.json()) as BillingOverview);
      router.refresh();
    } finally {
      setWorking(false);
    }
  }

  const needsPayment = (target: PlanCode) =>
    target !== "free" &&
    !(target === overview.plan && overview.plan_at_period_end) &&
    (!subscribed || (ORDER[target] > ORDER[overview.plan] && (overview.upgrade_charges[target] ?? 0) >= 100));

  return (
    <div className="flex flex-col gap-6">
      {returned && (
        <p role="status" className="flex items-start gap-2 rounded-lg border border-border bg-surface px-4 py-3 text-sm">
          <Info className="mt-0.5 h-4 w-4 shrink-0 text-accent" aria-hidden />
          {b.returned}
        </p>
      )}
      {!overview.payments_available && (
        <p className="flex items-start gap-2 rounded-lg border border-border bg-surface px-4 py-3 text-sm text-muted">
          <Info className="mt-0.5 h-4 w-4 shrink-0 text-accent" aria-hidden />
          <span>
            {b.unavailable(CONTACT_EMAIL)}{" "}
            <a href={`mailto:${CONTACT_EMAIL}`} className="text-foreground underline underline-offset-4">
              {b.contact}
            </a>
          </span>
        </p>
      )}

      <div className="grid gap-4 md:grid-cols-3">
        {CHOOSABLE.map((code) => {
          const isCurrent = code === overview.plan;
          const quota = PLANS[code].quota;
          const pendingHere = overview.plan_at_period_end === code;
          const canKeep = isCurrent && overview.plan_at_period_end !== null && overview.plan_at_period_end !== "free";
          const action = canKeep ? b.keep(name(code)) : code === "free" ? b.backToFree : b.choose(name(code));
          const disabled =
            !overview.payments_available || (isCurrent && !canKeep) || pendingHere || overview.plan === "enterprise";
          return (
            <Card
              key={code}
              className={cn("flex flex-col p-5", isCurrent && "border-accent/50 shadow-[0_0_60px_-30px_rgb(57_135_229/0.6)]")}
            >
              <div className="flex items-center justify-between gap-2">
                <h2 className="text-sm font-medium text-muted">{name(code)}</h2>
                {isCurrent && (
                  <span className="rounded-full border border-accent/40 px-2 py-0.5 text-[11px] text-foreground">
                    {b.yourPlan}
                  </span>
                )}
              </div>
              <p className="mt-3 text-2xl font-semibold tracking-tight">
                {code === "free" ? b.free : price(code)}
                {code !== "free" && <span className="ml-1 text-xs font-normal text-subtle">{b.perMonth}</span>}
              </p>
              {quota !== null && (
                <p className="mt-2 flex items-center gap-1.5 text-sm text-muted">
                  <Check className="h-4 w-4 text-good" aria-hidden />
                  {b.invoicesPerMonth(formatCount(quota, locale))}
                </p>
              )}
              {isCurrent && subscribed && !overview.plan_at_period_end && (
                <p className="mt-2 text-xs text-subtle">{b.renews(periodEnd)}</p>
              )}
              {isCurrent && overview.plan_at_period_end && (
                <p className="mt-2 text-xs text-warning">{b.scheduled(name(overview.plan_at_period_end), periodEnd)}</p>
              )}
              {isCurrent && subscribed && !overview.plan_at_period_end && (
                <button
                  type="button"
                  className="mt-3 w-fit text-xs text-muted underline underline-offset-4 hover:text-critical disabled:opacity-50"
                  disabled={!overview.payments_available}
                  onClick={() => {
                    setError(null);
                    setSelected("free");
                  }}
                >
                  {b.cancelSubscription}
                </button>
              )}
              <div className="mt-auto pt-5">
                {(!isCurrent || canKeep) && !(code === "free" && subscribed) && (
                  <Button
                    variant={code === "free" ? "ghost" : "secondary"}
                    className="w-full"
                    disabled={disabled}
                    onClick={() => {
                      setError(null);
                      setSelected(code);
                    }}
                  >
                    {action}
                  </Button>
                )}
              </div>
            </Card>
          );
        })}
      </div>

      {selected && (
        <Card className="flex flex-col gap-4 p-5">
          <p className="text-sm">{summary(selected)}</p>
          {needsPayment(selected) && !subscribed && (
            <div className="flex max-w-sm flex-col gap-1.5">
              <label htmlFor="payer-email" className="text-[13px] text-muted">
                {b.payerEmail}
              </label>
              <Input
                id="payer-email"
                type="email"
                value={payerEmail}
                onChange={(e) => setPayerEmail(e.target.value)}
                placeholder={overview.payer_email ?? ""}
              />
              <p className="text-xs text-subtle">{b.payerEmailHelp}</p>
            </div>
          )}
          {error && (
            <p role="alert" className="text-sm text-critical">
              {error}
            </p>
          )}
          <div className="flex gap-2">
            <Button disabled={working} onClick={() => change(selected)}>
              {working ? b.working : needsPayment(selected) ? b.goToPay : b.confirm}
            </Button>
            <Button variant="ghost" disabled={working} onClick={() => setSelected(null)}>
              {t.common.cancel}
            </Button>
          </div>
        </Card>
      )}

      <p className="text-sm text-muted">
        {b.enterprise}{" "}
        <a href={`mailto:${CONTACT_EMAIL}`} className="text-foreground underline underline-offset-4">
          {b.contact}
        </a>
      </p>
    </div>
  );
}
