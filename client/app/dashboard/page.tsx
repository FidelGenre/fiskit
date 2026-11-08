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
import { backendJson, mensajeError } from "@/lib/backend";
import { ambienteActual } from "@/lib/environment";
import type { ApiKey, Credential, Environment, Summary } from "@/lib/types";
import { formatearNumero } from "@/lib/utils";

export const metadata = { title: "Overview" };

export default function OverviewPage() {
  return (
    <>
      <PageHeader titulo="Overview" descripcion="Facturación del mes en curso, en hora de Argentina." />
      <Suspense fallback={<OverviewSkeleton />}>
        <Overview />
      </Suspense>
    </>
  );
}

async function Overview() {
  const ambiente = await ambienteActual();
  let resumen: Summary, credenciales: Credential[], claves: ApiKey[];
  try {
    [resumen, credenciales, claves] = await Promise.all([
      backendJson<Summary>(`dashboard/summary?environment=${ambiente}`),
      backendJson<Credential[]>("credentials"),
      backendJson<ApiKey[]>("api-keys"),
    ]);
  } catch (e) {
    return <ErrorCard mensaje={mensajeError(e)} />;
  }

  const tieneCertificado = credenciales.some((c) => c.environment === ambiente && c.status === "active");
  const tieneClave = claves.some((k) => k.environment === ambiente && !k.revoked_at);
  const finalizadas = resumen.invoices_authorized + resumen.invoices_rejected;

  return (
    <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
      <StatTile
        grande
        className="sm:col-span-2 lg:row-span-2"
        etiqueta="Facturas emitidas este mes"
        valor={formatearNumero(resumen.invoices_authorized)}
        variacion={variacionAbsoluta(resumen.invoices_authorized, resumen.invoices_authorized_previous)}
      >
        <dl className="mt-auto grid grid-cols-2 gap-4 border-t border-border pt-4 text-sm">
          <div>
            <dt className="text-xs text-muted">Rechazadas por ARCA</dt>
            <dd className="mt-1 font-medium">{formatearNumero(resumen.invoices_rejected)}</dd>
          </div>
          <div>
            <dt className="text-xs text-muted">En curso o por reconciliar</dt>
            <dd className="mt-1 font-medium">{formatearNumero(resumen.invoices_in_progress)}</dd>
          </div>
        </dl>
      </StatTile>

      <StatTile
        etiqueta="Tasa de éxito"
        valor={resumen.success_rate === null ? "—" : `${(resumen.success_rate * 100).toFixed(1)}%`}
        variacion={variacionPuntos(resumen.success_rate, resumen.success_rate_previous)}
        detalle={finalizadas === 0 ? "Todavía no hay facturas finalizadas" : `${formatearNumero(finalizadas)} facturas finalizadas`}
      />

      <QuotaMeter usadas={resumen.invoices_authorized} cuota={resumen.monthly_quota} />

      <PrimerosPasos ambiente={ambiente} tieneCertificado={tieneCertificado} tieneClave={tieneClave} />

      <Quickstart ambiente={ambiente} />
    </div>
  );
}

function PrimerosPasos({ ambiente, tieneCertificado, tieneClave }: { ambiente: Environment; tieneCertificado: boolean; tieneClave: boolean }) {
  const pasos = [
    { hecho: tieneCertificado, texto: `Conectá tu cuenta de ARCA de ${ambiente === "live" ? "producción" : "homologación"}`, href: "/dashboard/connect" },
    { hecho: tieneClave, texto: `Creá una API key ${ambiente === "live" ? "sk_live" : "sk_test"}`, href: "/dashboard/keys" },
  ] as const;
  return (
    <Card className="p-5 sm:col-span-2">
      <p className="text-[13px] text-muted">Configuración</p>
      <ul className="mt-3 divide-y divide-border">
        {pasos.map((paso) => (
          <li key={paso.href}>
            <Link href={paso.href} className="group flex items-center gap-3 py-2.5 text-sm">
              {paso.hecho ? (
                <CircleCheck className="h-4 w-4 shrink-0 text-good" aria-label="Completo" />
              ) : (
                <CircleDashed className="h-4 w-4 shrink-0 text-subtle" aria-label="Pendiente" />
              )}
              <span className={paso.hecho ? "text-muted line-through decoration-subtle" : ""}>{paso.texto}</span>
              <ArrowRight className="ml-auto h-4 w-4 text-subtle transition-transform group-hover:translate-x-0.5 group-hover:text-foreground" />
            </Link>
          </li>
        ))}
      </ul>
    </Card>
  );
}

function Quickstart({ ambiente }: { ambiente: Environment }) {
  const ejemplo = `curl http://localhost:8080/v1/invoices \\
  -H "Authorization: Bearer sk_${ambiente}_..." \\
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
        <CopyButton valor={ejemplo} etiqueta="Copiar ejemplo" />
      </div>
      <pre className="overflow-x-auto bg-background/60 p-5 font-mono text-[12.5px] leading-relaxed text-muted">
        <code>{ejemplo}</code>
      </pre>
    </Card>
  );
}

function variacionAbsoluta(actual: number, anterior: number) {
  const diferencia = actual - anterior;
  return {
    texto: `${diferencia > 0 ? "+" : ""}${formatearNumero(diferencia)}`,
    direccion: diferencia > 0 ? "sube" : diferencia < 0 ? "baja" : "igual",
    referencia: "vs. mismo período del mes anterior",
  } as const;
}

function variacionPuntos(actual: number | null, anterior: number | null) {
  if (actual === null || anterior === null) return null;
  const puntos = (actual - anterior) * 100;
  return {
    texto: `${puntos > 0 ? "+" : ""}${puntos.toFixed(1)} pp`,
    direccion: puntos > 0.05 ? "sube" : puntos < -0.05 ? "baja" : "igual",
    referencia: "vs. mes anterior",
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
