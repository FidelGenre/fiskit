import Link from "next/link";
import { Terminal } from "lucide-react";
import { ErrorCard } from "@/components/dashboard/error-card";
import { StatTile } from "@/components/dashboard/stat-tile";
import { CodeTabs } from "@/components/marketing/code-tabs";
import { Card } from "@/components/ui/card";
import { backendJson, errorMessage } from "@/lib/backend";
import { createInvoiceSamples, SAMPLE_BODIES } from "@/lib/code-samples";
import { currentEnvironment } from "@/lib/environment";
import { getMessages } from "@/lib/i18n/server";
import type { Locale } from "@/lib/i18n/locales";
import type { Messages } from "@/lib/i18n/messages";
import type { Summary } from "@/lib/types";
import { formatDecimal, formatNumber } from "@/lib/utils";

/** For those who integrate by API: the month's issued and rejected vouchers, and the minimal call. */
export async function ApiActivity() {
  const [environment, { locale, t }] = await Promise.all([currentEnvironment(), getMessages()]);
  let summary: Summary;
  try {
    summary = await backendJson<Summary>(`dashboard/summary?environment=${environment}`);
  } catch (e) {
    return <ErrorCard message={errorMessage(e, t)} />;
  }
  const finished = summary.invoices_authorized + summary.invoices_rejected;
  return (
    <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
      <StatTile
        label={t.overview.issued}
        value={formatNumber(summary.invoices_authorized, locale)}
        change={absoluteChange(summary.invoices_authorized, summary.invoices_authorized_previous, locale, t)}
        detail={`${t.overview.rejected}: ${formatNumber(summary.invoices_rejected, locale)} · ${t.overview.inProgress}: ${formatNumber(summary.invoices_in_progress, locale)}`}
      />
      <StatTile
        label={t.overview.successRate}
        value={summary.success_rate === null ? "—" : `${formatDecimal(summary.success_rate * 100, locale)}%`}
        change={pointChange(summary.success_rate, summary.success_rate_previous, locale, t)}
        detail={finished === 0 ? t.overview.noneFinished : t.overview.finished(formatNumber(finished, locale))}
      />
      <Card className="overflow-hidden sm:col-span-2">
        <div className="flex items-center justify-between gap-3 border-b border-border px-5 py-3">
          <div className="flex items-center gap-2 text-[13px] text-muted">
            <Terminal className="h-4 w-4 text-subtle" aria-hidden />
            {t.overview.firstInvoice}
          </div>
          <Link href="/developers" className="text-[13px] text-muted transition-colors hover:text-foreground">
            {t.overview.fullGuide} →
          </Link>
        </div>
        <div className="p-4">
          <CodeTabs samples={createInvoiceSamples(SAMPLE_BODIES.invoiceC, "order-0001")} title={t.overview.firstInvoice} />
        </div>
      </Card>
    </div>
  );
}

function absoluteChange(current: number, previous: number, locale: Locale, t: Messages) {
  const difference = current - previous;
  return {
    text: `${difference > 0 ? "+" : ""}${formatNumber(difference, locale)}`,
    direction: difference > 0 ? "up" : difference < 0 ? "down" : "same",
    reference: t.overview.vsSamePeriod,
  } as const;
}

function pointChange(current: number | null, previous: number | null, locale: Locale, t: Messages) {
  if (current === null || previous === null) return null;
  const points = (current - previous) * 100;
  return {
    text: `${points > 0 ? "+" : ""}${formatDecimal(points, locale)} pp`,
    direction: points > 0.05 ? "up" : points < -0.05 ? "down" : "same",
    reference: t.overview.vsLastMonth,
  } as const;
}
