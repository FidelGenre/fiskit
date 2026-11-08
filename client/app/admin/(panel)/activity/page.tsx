import { Suspense } from "react";
import { History } from "lucide-react";
import { ErrorCard } from "@/components/dashboard/error-card";
import { PageHeader } from "@/components/dashboard/page-header";
import { Badge } from "@/components/ui/badge";
import { Card } from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { adminJson, mensajeErrorAdmin } from "@/lib/admin";
import type { AdminActivity } from "@/lib/types";
import { formatearFechaHora } from "@/lib/utils";

export const metadata = { title: "Actividad" };

const ACCIONES = {
  login: { etiqueta: "Ingreso", tono: "neutral" },
  suspend_company: { etiqueta: "Suspendió", tono: "critical" },
  reactivate_company: { etiqueta: "Reactivó", tono: "good" },
} as const;

export default function AdminActivityPage() {
  return (
    <>
      <PageHeader
        titulo="Actividad"
        descripcion="Qué hizo cada admin y cuándo. Este registro no se puede editar ni borrar."
      />
      <Suspense fallback={<Skeleton className="h-96" />}>
        <Acciones />
      </Suspense>
    </>
  );
}

async function Acciones() {
  let acciones: AdminActivity[];
  try {
    acciones = await adminJson<AdminActivity[]>("activity");
  } catch (e) {
    return <ErrorCard mensaje={mensajeErrorAdmin(e)} />;
  }
  if (acciones.length === 0) {
    return (
      <Card className="flex flex-col items-center gap-2 px-6 py-16 text-center">
        <History className="h-5 w-5 text-subtle" aria-hidden />
        <p className="text-sm font-medium">Sin actividad todavía</p>
      </Card>
    );
  }
  return (
    <Card className="overflow-hidden">
      <div className="overflow-x-auto">
        <table className="w-full min-w-[680px] text-left text-[13px]">
          <thead className="border-b border-border text-xs text-subtle">
            <tr>
              <th className="px-5 py-3 font-medium">Fecha</th>
              <th className="px-5 py-3 font-medium">Admin</th>
              <th className="px-5 py-3 font-medium">Acción</th>
              <th className="px-5 py-3 font-medium">Empresa</th>
              <th className="px-5 py-3 font-medium">Motivo</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-border">
            {acciones.map((accion) => {
              const tipo = ACCIONES[accion.action] ?? { etiqueta: accion.action, tono: "neutral" as const };
              return (
                <tr key={accion.id} className="transition-colors hover:bg-surface-raised/60">
                  <td className="whitespace-nowrap px-5 py-3 tabular-nums text-muted">
                    {formatearFechaHora(accion.created_at)}
                  </td>
                  <td className="px-5 py-3 text-muted">{accion.admin_email}</td>
                  <td className="px-5 py-3">
                    <Badge tone={tipo.tono}>{tipo.etiqueta}</Badge>
                  </td>
                  <td className="px-5 py-3">{accion.company_name ?? "—"}</td>
                  <td className="max-w-[320px] px-5 py-3 text-muted">{accion.details ?? "—"}</td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
    </Card>
  );
}
