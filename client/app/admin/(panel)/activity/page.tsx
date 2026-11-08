import { Suspense } from "react";
import { History } from "lucide-react";
import { ErrorCard } from "@/components/dashboard/error-card";
import { PageHeader } from "@/components/dashboard/page-header";
import { Badge } from "@/components/ui/badge";
import { Card } from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { adminJson, adminErrorMessage } from "@/lib/admin";
import type { AdminActivity } from "@/lib/types";
import { formatDateTime } from "@/lib/utils";

export const metadata = { title: "Actividad" };

const ACTIONS = {
  login: { label: "Ingreso", tone: "neutral" },
  suspend_company: { label: "Suspendió", tone: "critical" },
  reactivate_company: { label: "Reactivó", tone: "good" },
} as const;

export default function AdminActivityPage() {
  return (
    <>
      <PageHeader
        title="Actividad"
        description="Qué hizo cada admin y cuándo. Este registro no se puede editar ni borrar."
      />
      <Suspense fallback={<Skeleton className="h-96" />}>
        <Actions />
      </Suspense>
    </>
  );
}

async function Actions() {
  let actions: AdminActivity[];
  try {
    actions = await adminJson<AdminActivity[]>("activity");
  } catch (e) {
    return <ErrorCard message={adminErrorMessage(e)} />;
  }
  if (actions.length === 0) {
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
            {actions.map((action) => {
              const contentType = ACTIONS[action.action] ?? { label: action.action, tone: "neutral" as const };
              return (
                <tr key={action.id} className="transition-colors hover:bg-surface-raised/60">
                  <td className="whitespace-nowrap px-5 py-3 tabular-nums text-muted">
                    {formatDateTime(action.created_at)}
                  </td>
                  <td className="px-5 py-3 text-muted">{action.admin_email}</td>
                  <td className="px-5 py-3">
                    <Badge tone={contentType.tone}>{contentType.label}</Badge>
                  </td>
                  <td className="px-5 py-3">{action.company_name ?? "—"}</td>
                  <td className="max-w-[320px] px-5 py-3 text-muted">{action.details ?? "—"}</td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
    </Card>
  );
}
