import { Suspense } from "react";
import Link from "next/link";
import { ArrowRight, CircleCheck, CircleDashed, Terminal } from "lucide-react";
import { PageHeader } from "@/components/dashboard/page-header";
import { StatTile } from "@/components/dashboard/stat-tile";
import { QuotaMeter } from "@/components/dashboard/quota-meter";
import { CopyButton } from "@/components/dashboard/copy-button";
import { ErrorCard } from "@/components/dashboard/error-card";
import { Card } from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { backendJson, errorMessage } from "@/lib/backend";
import { currentEnvironment } from "@/lib/environment";
import type { ApiKey, Credential, Environment, Summary } from "@/lib/types";
import { formatNumber } from "@/lib/utils";

export const metadata = { title: "Overview" };

export default function OverviewPage() {
  return (
    <>
      <PageHeader title="Overview" description="Facturación del mes en curso, en hora de Argentina." />
      <Suspense fallback={<OverviewSkeleton />}>
        <Overview />
      </Suspense>
    </>
  );
}

async function Overview() {
  const environment = await currentEnvironment();
  let summary: Summary, credentials: Credential[], keys: ApiKey[];
  try {
    [summary, credentials, keys] = await Promise.all([
      backendJson<Summary>(`dashboard/summary?environment=${environment}`),
      backendJson<Credential[]>("credentials"),
      backendJson<ApiKey[]>("api-keys"),
    ]);
  } catch (e) {
    return <ErrorCard message={errorMessage(e)} />;
  }

  const hasCertificate = credentials.some((c) => c.environment === environment && c.status === "active");
  const hasKey = keys.some((k) => k.environment === environment && !k.revoked_at);
  const finished = summary.invoices_authorized + summary.invoices_rejected;

  return (
    <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
      <StatTile
        large
        className="sm:col-span-2 lg:row-span-2"
        label="Facturas emitidas este mes"
        value={formatNumber(summary.invoices_authorized)}
        change={absoluteChange(summary.invoices_authorized, summary.invoices_authorized_previous)}
      >
        <dl className="mt-auto grid grid-cols-2 gap-4 border-t border-border pt-4 text-sm">
          <div>
            <dt className="text-xs text-muted">Rechazadas por ARCA</dt>
            <dd className="mt-1 font-medium">{formatNumber(summary.invoices_rejected)}</dd>
          </div>
          <div>
            <dt className="text-xs text-muted">En curso o por reconciliar</dt>
            <dd className="mt-1 font-medium">{formatNumber(summary.invoices_in_progress)}</dd>
          </div>
        </dl>
      </StatTile>

      <StatTile
        label="Tasa de éxito"
        value={summary.success_rate === null ? "—" : `${(summary.success_rate * 100).toFixed(1)}%`}
        change={pointChange(summary.success_rate, summary.success_rate_previous)}
        detail={finished === 0 ? "Todavía no hay facturas finalizadas" : `${formatNumber(finished)} facturas finalizadas`}
      />

      <QuotaMeter used={summary.invoices_authorized} quota={summary.monthly_quota} />

      <FirstSteps environment={environment} hasCertificate={hasCertificate} hasKey={hasKey} />

      <Quickstart environment={environment} />
    </div>
  );
}

function FirstSteps({ environment, hasCertificate, hasKey }: { environment: Environment; hasCertificate: boolean; hasKey: boolean }) {
  const steps = [
    { done: hasCertificate, text: `Conectá tu cuenta de ARCA de ${environment === "live" ? "producción" : "homologación"}`, href: "/dashboard/connect" },
    { done: hasKey, text: `Creá una API key ${environment === "live" ? "sk_live" : "sk_test"}`, href: "/dashboard/keys" },
  ] as const;
  return (
    <Card className="p-5 sm:col-span-2">
      <p className="text-[13px] text-muted">Configuración</p>
      <ul className="mt-3 divide-y divide-border">
        {steps.map((step) => (
          <li key={step.href}>
            <Link href={step.href} className="group flex items-center gap-3 py-2.5 text-sm">
              {step.done ? (
                <CircleCheck className="h-4 w-4 shrink-0 text-good" aria-label="Completo" />
              ) : (
                <CircleDashed className="h-4 w-4 shrink-0 text-subtle" aria-label="Pendiente" />
              )}
              <span className={step.done ? "text-muted line-through decoration-subtle" : ""}>{step.text}</span>
              <ArrowRight className="ml-auto h-4 w-4 text-subtle transition-transform group-hover:translate-x-0.5 group-hover:text-foreground" />
            </Link>
          </li>
        ))}
      </ul>
    </Card>
  );
}

function Quickstart({ environment }: { environment: Environment }) {
  const example = `curl http://localhost:8080/v1/invoices \\
  -H "Authorization: Bearer sk_${environment}_..." \\
  -H "Idempotency-Key: pedido-0001" \\
  -H "Content-Type: application/json" \\
  -d '{
    "point_of_sale": 1,
    "voucher_type": "invoice_c",
    "concept": "products",
    "receiver": { "document_type": "final_consumer", "document_number": 0, "vat_condition_id": 5 },
    "amounts": { "total": 1500.00, "net": 1500.00 }
  }'`;
  return (
    <Card className="overflow-hidden sm:col-span-2 lg:col-span-4">
      <div className="flex items-center justify-between border-b border-border px-5 py-3">
        <div className="flex items-center gap-2 text-[13px] text-muted">
          <Terminal className="h-4 w-4 text-subtle" aria-hidden />
          Emití tu primera factura
        </div>
        <CopyButton value={example} label="Copiar ejemplo" />
      </div>
      <pre className="overflow-x-auto bg-background/60 p-5 font-mono text-[12.5px] leading-relaxed text-muted">
        <code>{example}</code>
      </pre>
    </Card>
  );
}

function absoluteChange(current: number, previous: number) {
  const difference = current - previous;
  return {
    text: `${difference > 0 ? "+" : ""}${formatNumber(difference)}`,
    direction: difference > 0 ? "sube" : difference < 0 ? "baja" : "igual",
    reference: "vs. mismo período del mes anterior",
  } as const;
}

function pointChange(current: number | null, previous: number | null) {
  if (current === null || previous === null) return null;
  const points = (current - previous) * 100;
  return {
    text: `${points > 0 ? "+" : ""}${points.toFixed(1)} pp`,
    direction: points > 0.05 ? "sube" : points < -0.05 ? "baja" : "igual",
    reference: "vs. mes anterior",
  } as const;
}

function OverviewSkeleton() {
  return (
    <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
      <Skeleton className="h-64 sm:col-span-2 lg:row-span-2 lg:h-auto" />
      <Skeleton className="h-36" />
      <Skeleton className="h-36" />
      <Skeleton className="h-36 sm:col-span-2" />
      <Skeleton className="h-64 sm:col-span-2 lg:col-span-4" />
    </div>
  );
}
