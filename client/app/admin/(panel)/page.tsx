import { Suspense } from "react";
import { Building2, Search } from "lucide-react";
import { CompanyActions } from "@/components/admin/company-actions";
import { ErrorCard } from "@/components/dashboard/error-card";
import { PageHeader } from "@/components/dashboard/page-header";
import { StatTile } from "@/components/dashboard/stat-tile";
import { Badge } from "@/components/ui/badge";
import { Card } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Skeleton } from "@/components/ui/skeleton";
import { adminJson, mensajeErrorAdmin } from "@/lib/admin";
import type { AdminCompany, PlatformOverview } from "@/lib/types";
import { formatearFecha, formatearFechaHora, formatearNumero } from "@/lib/utils";

export const metadata = { title: "Empresas" };

const ESTADOS = {
  active: { etiqueta: "Activa", tono: "good" },
  suspended: { etiqueta: "Suspendida", tono: "critical" },
  closed: { etiqueta: "Cerrada", tono: "neutral" },
} as const;

export default function AdminCompaniesPage({ searchParams }: PageProps<"/admin">) {
  return (
    <>
      <PageHeader titulo="Empresas" descripcion="Todas las empresas registradas en la plataforma." />
      <Suspense fallback={<Skeleton className="mb-8 h-28" />}>
        <Resumen />
      </Suspense>
      <Suspense fallback={<Skeleton className="h-96" />}>
        <Empresas searchParams={searchParams} />
      </Suspense>
    </>
  );
}

async function Resumen() {
  let resumen: PlatformOverview;
  try {
    resumen = await adminJson<PlatformOverview>("overview");
  } catch (e) {
    return <ErrorCard mensaje={mensajeErrorAdmin(e)} />;
  }
  return (
    <div className="mb-8 grid grid-cols-2 gap-4 lg:grid-cols-4">
      <StatTile etiqueta="Empresas" valor={formatearNumero(resumen.companies)} />
      <StatTile etiqueta="Activas" valor={formatearNumero(resumen.active)} />
      <StatTile etiqueta="Suspendidas" valor={formatearNumero(resumen.suspended)} />
      <StatTile
        etiqueta="Facturas live este mes"
        valor={formatearNumero(resumen.invoices_this_month)}
        detalle="Autorizadas, de todas las empresas"
      />
    </div>
  );
}

async function Empresas({ searchParams }: { searchParams: PageProps<"/admin">["searchParams"] }) {
  const { q } = await searchParams;
  const busqueda = typeof q === "string" ? q.slice(0, 100) : "";
  let empresas: AdminCompany[];
  try {
    empresas = await adminJson<AdminCompany[]>(`companies${busqueda ? `?q=${encodeURIComponent(busqueda)}` : ""}`);
  } catch (e) {
    return <ErrorCard mensaje={mensajeErrorAdmin(e)} />;
  }

  return (
    <Card className="overflow-hidden">
      {/* GET: la búsqueda queda en la URL y se puede compartir / the search stays in the URL */}
      <form className="flex items-center gap-2 border-b border-border p-3" role="search">
        <Search className="ml-1 h-4 w-4 shrink-0 text-subtle" aria-hidden />
        <Input
          name="q"
          defaultValue={busqueda}
          placeholder="Buscar por nombre o email"
          aria-label="Buscar empresas"
          className="h-8 border-transparent bg-transparent hover:border-transparent"
        />
      </form>
      {empresas.length === 0 ? (
        <div className="flex flex-col items-center gap-2 px-6 py-16 text-center">
          <Building2 className="h-5 w-5 text-subtle" aria-hidden />
          <p className="text-sm font-medium">{busqueda ? "Ninguna empresa coincide" : "Todavía no hay empresas"}</p>
        </div>
      ) : (
        // relative: el texto solo para lectores de pantalla (sr-only) es absoluto y sin esto se
        // escapa del scroll horizontal, ensanchando la página en el celular
        <div className="relative overflow-x-auto">
          <table className="w-full min-w-[860px] text-left text-[13px]">
            <thead className="border-b border-border text-xs text-subtle">
              <tr>
                <th className="px-5 py-3 font-medium">Empresa</th>
                <th className="px-5 py-3 font-medium">Dueño</th>
                <th className="px-5 py-3 font-medium">Estado</th>
                <th className="px-5 py-3 text-right font-medium">Facturas del mes</th>
                <th className="px-5 py-3 text-right font-medium">Claves</th>
                <th className="px-5 py-3 font-medium">Último ingreso</th>
                <th className="px-5 py-3 font-medium">
                  <span className="sr-only">Acciones</span>
                </th>
              </tr>
            </thead>
            <tbody className="divide-y divide-border">
              {empresas.map((empresa) => (
                <tr key={empresa.id} className="align-top transition-colors hover:bg-surface-raised/60">
                  <td className="px-5 py-3">
                    <p className="font-medium text-foreground">{empresa.name}</p>
                    <p className="text-subtle">Alta {formatearFecha(empresa.created_at)}</p>
                  </td>
                  <td className="px-5 py-3">
                    <p className="text-foreground">{empresa.owner_name ?? "—"}</p>
                    <p className="text-subtle">
                      {empresa.owner_email ?? empresa.contact_email}
                      {!empresa.email_verified && <span className="ml-1.5 text-warning">· sin verificar</span>}
                    </p>
                  </td>
                  <td className="px-5 py-3">
                    <Badge tone={ESTADOS[empresa.status].tono}>{ESTADOS[empresa.status].etiqueta}</Badge>
                  </td>
                  <td className="px-5 py-3 text-right tabular-nums">
                    {formatearNumero(empresa.invoices_this_month)}
                    <p className="text-subtle">{formatearNumero(empresa.invoices_total)} en total</p>
                  </td>
                  <td className="px-5 py-3 text-right tabular-nums">{empresa.active_api_keys}</td>
                  <td className="whitespace-nowrap px-5 py-3 tabular-nums text-muted">
                    {empresa.last_login_at ? formatearFechaHora(empresa.last_login_at) : "Nunca"}
                  </td>
                  <td className="px-5 py-3 text-right">
                    {empresa.status !== "closed" && (
                      <CompanyActions id={empresa.id} nombre={empresa.name} suspendida={empresa.status === "suspended"} />
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </Card>
  );
}
