import { Reveal } from "@/components/ui/reveal";
import type { Metadata } from "next";
import { Radio } from "lucide-react";
import { getMessages } from "@/lib/i18n/server";
import { ErrorCard } from "@/components/dashboard/error-card";
import { LiveRefresh } from "@/components/dashboard/live-refresh";
import { PageHeader } from "@/components/dashboard/page-header";
import { RowTransition } from "@/components/dashboard/row-transition";
import { Badge } from "@/components/ui/badge";
import { Card } from "@/components/ui/card";
import { TableSkeleton } from "@/components/ui/skeleton";
import { adminErrorMessage, adminJson } from "@/lib/admin";
import type { AdminLiveInvoice } from "@/lib/types";
import { formatDateTime } from "@/lib/utils";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: t.admin.live.title };
}

const TONES: Record<string, "neutral" | "good" | "warning" | "critical" | "accent"> = {
  pending: "neutral",
  processing: "accent",
  authorized: "good",
  rejected: "critical",
  reconciling: "warning",
  failed: "critical",
};

export default async function AdminLivePage() {
  const { t } = await getMessages();
  return (
    <>
      <PageHeader title={t.admin.live.title} description={t.admin.live.description} />
      <Reveal fallback={<TableSkeleton columns={6} rows={8} />}>
        <Feed />
      </Reveal>
    </>
  );
}

async function Feed() {
  const { locale, t } = await getMessages();
  const l = t.admin.live;
  let invoices: AdminLiveInvoice[];
  try {
    invoices = await adminJson<AdminLiveInvoice[]>("invoices");
  } catch (e) {
    return <ErrorCard message={adminErrorMessage(e, t)} />;
  }
  const statuses: Record<string, string> = t.logs.statuses;
  return (
    <>
      <LiveRefresh />
      {invoices.length === 0 ? (
        <Card className="flex flex-col items-center gap-2 px-6 py-16 text-center">
          <Radio className="h-5 w-5 text-subtle" aria-hidden />
          <p className="text-sm font-medium">{l.empty}</p>
        </Card>
      ) : (
        <Card className="overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full min-w-[860px] text-left text-[13px]">
              <thead className="border-b border-border text-xs text-subtle">
                <tr>
                  <th className="px-5 py-3 font-medium">{l.columns.time}</th>
                  <th className="px-5 py-3 font-medium">{l.columns.company}</th>
                  <th className="px-5 py-3 font-medium">{l.columns.voucher}</th>
                  <th className="px-5 py-3 font-medium">{l.columns.origin}</th>
                  <th className="px-5 py-3 text-right font-medium">{l.columns.total}</th>
                  <th className="px-5 py-3 font-medium">{l.columns.status}</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-border">
                {invoices.map((invoice) => {
                  const letter = invoice.voucher_type.slice(-1).toUpperCase();
                  const kind = invoice.voucher_type.slice(0, -2) as "invoice" | "credit_note" | "debit_note";
                  const number = invoice.number === null
                    ? `${String(invoice.point_of_sale).padStart(4, "0")}-…`
                    : `${String(invoice.point_of_sale).padStart(4, "0")}-${String(invoice.number).padStart(8, "0")}`;
                  // Seconds from creation to the last change: how long ARCA took for a final invoice
                  const seconds = Math.max(0, (Date.parse(invoice.updated_at) - Date.parse(invoice.created_at)) / 1000);
                  return (
                    <RowTransition key={invoice.id}>
                      <tr className="align-top transition-colors hover:bg-surface-raised/60">
                        <td className="whitespace-nowrap px-5 py-3 tabular-nums text-muted">
                          {formatDateTime(invoice.created_at, locale)}
                        </td>
                        <td className="max-w-[220px] truncate px-5 py-3">{invoice.company_name}</td>
                        <td className="whitespace-nowrap px-5 py-3">
                          {t.invoices.kinds[kind]} {letter}
                          <span className="ml-2 font-mono text-muted">{number}</span>
                          {invoice.environment === "test" && (
                            <span className="ml-2 rounded border border-warning/40 px-1.5 py-0.5 text-[10px] uppercase text-warning">
                              test
                            </span>
                          )}
                        </td>
                        <td className="whitespace-nowrap px-5 py-3 text-muted">{l.origins[invoice.origin] ?? invoice.origin}</td>
                        <td className="whitespace-nowrap px-5 py-3 text-right font-mono tabular-nums">
                          $ {Number(invoice.total).toLocaleString(locale === "es" ? "es-AR" : "en-US", { minimumFractionDigits: 2 })}
                        </td>
                        <td className="px-5 py-3">
                          <Badge tone={TONES[invoice.status] ?? "neutral"}>{statuses[invoice.status] ?? invoice.status}</Badge>
                          {invoice.status === "authorized" && seconds < 120 && (
                            <span className="ml-2 font-mono text-xs text-subtle">{seconds.toFixed(1)} s</span>
                          )}
                          {invoice.error && <p className="mt-1 max-w-[280px] text-xs text-critical line-clamp-2">{invoice.error}</p>}
                        </td>
                      </tr>
                    </RowTransition>
                  );
                })}
              </tbody>
            </table>
          </div>
        </Card>
      )}
    </>
  );
}
