import { Suspense } from "react";
import { ScrollText } from "lucide-react";
import { PageHeader } from "@/components/dashboard/page-header";
import { ErrorCard } from "@/components/dashboard/error-card";
import { Badge } from "@/components/ui/badge";
import { Card } from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { backendJson, mensajeError } from "@/lib/backend";
import { ambienteActual } from "@/lib/environment";
import type { InvoiceEvent } from "@/lib/types";
import { formatearFechaHora } from "@/lib/utils";

export const metadata = { title: "Logs" };

const ESTADOS: Record<string, { etiqueta: string; tono: "neutral" | "good" | "warning" | "critical" | "accent" }> = {
  pending: { etiqueta: "Pendiente", tono: "neutral" },
  processing: { etiqueta: "Procesando", tono: "accent" },
  authorized: { etiqueta: "Autorizada", tono: "good" },
  rejected: { etiqueta: "Rechazada", tono: "critical" },
  reconciling: { etiqueta: "Reconciliando", tono: "warning" },
  failed: { etiqueta: "Fallida", tono: "critical" },
};

export default function LogsPage() {
  return (
    <>
      <PageHeader titulo="Logs" descripcion="Historial de cada factura: cambios de estado y llamadas a ARCA." />
      <Suspense fallback={<Skeleton className="h-96" />}>
        <Eventos />
      </Suspense>
    </>
  );
}

async function Eventos() {
  const ambiente = await ambienteActual();
  let eventos: InvoiceEvent[];
  try {
    eventos = await backendJson<InvoiceEvent[]>(`dashboard/events?environment=${ambiente}&limit=100`);
  } catch (e) {
    return <ErrorCard mensaje={mensajeError(e)} />;
  }

  if (eventos.length === 0) {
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
            {eventos.map((evento) => (
              <tr key={evento.id} className="transition-colors hover:bg-surface-raised/60">
                <td className="whitespace-nowrap px-5 py-3 tabular-nums text-muted">{formatearFechaHora(evento.occurred_at)}</td>
                <td className="whitespace-nowrap px-5 py-3">
                  <span className="font-mono text-foreground">{evento.invoice_id.slice(0, 8)}</span>
                  <span className="ml-2 text-subtle">
                    PV {evento.point_of_sale} · {evento.voucher_type.replaceAll("_", " ")}
                    {evento.number !== null && ` #${evento.number}`}
                  </span>
                </td>
                <td className="whitespace-nowrap px-5 py-3">
                  {evento.event_type === "AUTHORITY_ERROR" ? (
                    <Badge tone="critical">Error de ARCA</Badge>
                  ) : evento.new_status ? (
                    <span className="flex items-center gap-1.5">
                      {evento.previous_status && (
                        <>
                          <span className="text-subtle">{ESTADOS[evento.previous_status]?.etiqueta ?? evento.previous_status}</span>
                          <span className="text-subtle" aria-label="a">→</span>
                        </>
                      )}
                      <Badge tone={ESTADOS[evento.new_status]?.tono ?? "neutral"}>
                        {ESTADOS[evento.new_status]?.etiqueta ?? evento.new_status}
                      </Badge>
                    </span>
                  ) : (
                    evento.event_type
                  )}
                </td>
                <td className="whitespace-nowrap px-5 py-3 font-mono text-muted">{evento.authority_operation ?? "—"}</td>
                <td className="max-w-[340px] px-5 py-3 text-muted">
                  {evento.error_code && <span className="mr-1.5 font-mono text-foreground">{evento.error_code}</span>}
                  <span className="line-clamp-2">{evento.message ?? "—"}</span>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </Card>
  );
}
