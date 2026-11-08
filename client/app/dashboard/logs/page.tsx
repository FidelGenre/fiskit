import { Suspense } from "react";
import { ScrollText } from "lucide-react";
import { PageHeader } from "@/components/dashboard/page-header";
import { ErrorCard } from "@/components/dashboard/error-card";
import { Badge } from "@/components/ui/badge";
import { Card } from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { backendJson, errorMessage } from "@/lib/backend";
import { currentEnvironment } from "@/lib/environment";
import type { InvoiceEvent } from "@/lib/types";
import { formatDateTime } from "@/lib/utils";

export const metadata = { title: "Logs" };

const STATUSES: Record<string, { label: string; tone: "neutral" | "good" | "warning" | "critical" | "accent" }> = {
  pending: { label: "Pendiente", tone: "neutral" },
  processing: { label: "Procesando", tone: "accent" },
  authorized: { label: "Autorizada", tone: "good" },
  rejected: { label: "Rechazada", tone: "critical" },
  reconciling: { label: "Reconciliando", tone: "warning" },
  failed: { label: "Fallida", tone: "critical" },
};

export default function LogsPage() {
  return (
    <>
      <PageHeader title="Logs" description="Historial de cada factura: cambios de estado y llamadas a ARCA." />
      <Suspense fallback={<Skeleton className="h-96" />}>
        <Events />
      </Suspense>
    </>
  );
}

async function Events() {
  const environment = await currentEnvironment();
  let events: InvoiceEvent[];
  try {
    events = await backendJson<InvoiceEvent[]>(`dashboard/events?environment=${environment}&limit=100`);
  } catch (e) {
    return <ErrorCard message={errorMessage(e)} />;
  }

  if (events.length === 0) {
    return (
      <Card className="flex flex-col items-center gap-2 px-6 py-16 text-center">
        <ScrollText className="h-5 w-5 text-subtle" aria-hidden />
        <p className="text-sm font-medium">Sin actividad todavía</p>
        <p className="text-[13px] text-muted">Los eventos aparecen cuando emitís facturas con una clave de este ambiente.</p>
      </Card>
    );
  }

  return (
    <Card className="overflow-hidden">
      <div className="overflow-x-auto">
        <table className="w-full min-w-[760px] text-left text-[13px]">
          <thead className="border-b border-border text-xs text-subtle">
            <tr>
              <th className="px-5 py-3 font-medium">Fecha</th>
              <th className="px-5 py-3 font-medium">Factura</th>
              <th className="px-5 py-3 font-medium">Evento</th>
              <th className="px-5 py-3 font-medium">Operación ARCA</th>
              <th className="px-5 py-3 font-medium">Detalle</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-border">
            {events.map((event) => (
              <tr key={event.id} className="transition-colors hover:bg-surface-raised/60">
                <td className="whitespace-nowrap px-5 py-3 tabular-nums text-muted">{formatDateTime(event.occurred_at)}</td>
                <td className="whitespace-nowrap px-5 py-3">
                  <span className="font-mono text-foreground">{event.invoice_id.slice(0, 8)}</span>
                  <span className="ml-2 text-subtle">
                    PV {event.point_of_sale} · {event.voucher_type.replaceAll("_", " ")}
                    {event.number !== null && ` #${event.number}`}
                  </span>
                </td>
                <td className="whitespace-nowrap px-5 py-3">
                  {event.event_type === "AUTHORITY_ERROR" ? (
                    <Badge tone="critical">Error de ARCA</Badge>
                  ) : event.new_status ? (
                    <span className="flex items-center gap-1.5">
                      {event.previous_status && (
                        <>
                          <span className="text-subtle">{STATUSES[event.previous_status]?.label ?? event.previous_status}</span>
                          <span className="text-subtle" aria-label="a">→</span>
                        </>
                      )}
                      <Badge tone={STATUSES[event.new_status]?.tone ?? "neutral"}>
                        {STATUSES[event.new_status]?.label ?? event.new_status}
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
