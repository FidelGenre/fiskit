import { Reveal } from "@/components/ui/reveal";
import type { Metadata } from "next";
import { getMessages } from "@/lib/i18n/server";
import { ScrollText } from "lucide-react";
import { PageHeader } from "@/components/dashboard/page-header";
import { ErrorCard } from "@/components/dashboard/error-card";
import { Badge } from "@/components/ui/badge";
import { Card } from "@/components/ui/card";
import { TableSkeleton } from "@/components/ui/skeleton";
import { backendJson, errorMessage } from "@/lib/backend";
import { currentEnvironment } from "@/lib/environment";
import type { InvoiceEvent } from "@/lib/types";
import { formatDateTime } from "@/lib/utils";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: t.logs.title };
}

const TONES: Record<string, "neutral" | "good" | "warning" | "critical" | "accent"> = {
  pending: "neutral",
  processing: "accent",
  authorized: "good",
  rejected: "critical",
  reconciling: "warning",
  failed: "critical",
};

export default async function LogsPage() {
  const { t } = await getMessages();
  return (
    <>
      <PageHeader title={t.logs.title} description={t.logs.description} />
      <Reveal fallback={<TableSkeleton columns={5} />}>
        <Events />
      </Reveal>
    </>
  );
}

async function Events() {
  const [environment, { locale, t }] = await Promise.all([currentEnvironment(), getMessages()]);
  const statuses: Record<string, string> = t.logs.statuses;
  let events: InvoiceEvent[];
  try {
    events = await backendJson<InvoiceEvent[]>(`dashboard/events?environment=${environment}&limit=100`);
  } catch (e) {
    return <ErrorCard message={errorMessage(e, t)} />;
  }

  if (events.length === 0) {
    return (
      <Card className="flex flex-col items-center gap-2 px-6 py-16 text-center">
        <ScrollText className="h-5 w-5 text-subtle" aria-hidden />
        <p className="text-sm font-medium">{t.logs.emptyTitle}</p>
        <p className="text-[13px] text-muted">{t.logs.emptyHelp}</p>
      </Card>
    );
  }

  return (
    <Card className="overflow-hidden">
      <div className="overflow-x-auto">
        <table className="w-full min-w-[760px] text-left text-[13px]">
          <thead className="border-b border-border text-xs text-subtle">
            <tr>
              <th className="px-5 py-3 font-medium">{t.logs.columns.date}</th>
              <th className="px-5 py-3 font-medium">{t.logs.columns.invoice}</th>
              <th className="px-5 py-3 font-medium">{t.logs.columns.event}</th>
              <th className="px-5 py-3 font-medium">{t.logs.columns.operation}</th>
              <th className="px-5 py-3 font-medium">{t.logs.columns.detail}</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-border">
            {events.map((event) => (
              <tr key={event.id} className="transition-colors hover:bg-surface-raised/60">
                <td className="whitespace-nowrap px-5 py-3 tabular-nums text-muted">{formatDateTime(event.occurred_at, locale)}</td>
                <td className="whitespace-nowrap px-5 py-3">
                  <span className="font-mono text-foreground">{event.invoice_id.slice(0, 8)}</span>
                  <span className="ml-2 text-subtle">
                    {t.logs.pointOfSale} {event.point_of_sale} · {event.voucher_type.replaceAll("_", " ")}
                    {event.number !== null && ` #${event.number}`}
                  </span>
                </td>
                <td className="whitespace-nowrap px-5 py-3">
                  {event.event_type === "AUTHORITY_ERROR" ? (
                    <Badge tone="critical">{t.logs.arcaError}</Badge>
                  ) : event.new_status ? (
                    <span className="flex items-center gap-1.5">
                      {event.previous_status && (
                        <>
                          <span className="text-subtle">{statuses[event.previous_status] ?? event.previous_status}</span>
                          <span className="text-subtle" aria-label={t.logs.to}>→</span>
                        </>
                      )}
                      <Badge tone={TONES[event.new_status] ?? "neutral"}>
                        {statuses[event.new_status] ?? event.new_status}
                      </Badge>
                    </span>
                  ) : (
                    event.event_type
                  )}
                </td>
                <td className="whitespace-nowrap px-5 py-3 font-mono text-muted">{event.authority_operation ?? "—"}</td>
                <td className="max-w-[340px] px-5 py-3 text-muted">
                  {event.error_code && <span className="mr-1.5 font-mono text-foreground">{event.error_code}</span>}
                  <span className="line-clamp-2">{event.message ?? "—"}</span>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </Card>
  );
}
