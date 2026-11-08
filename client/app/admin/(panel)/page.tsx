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
import { adminJson, adminErrorMessage } from "@/lib/admin";
import type { AdminCompany, PlatformOverview } from "@/lib/types";
import { formatDate, formatDateTime, formatNumber } from "@/lib/utils";

export const metadata = { title: "Empresas" };

const STATUSES = {
  active: { label: "Activa", tone: "good" },
  suspended: { label: "Suspendida", tone: "critical" },
  closed: { label: "Cerrada", tone: "neutral" },
} as const;

export default function AdminCompaniesPage({ searchParams }: PageProps<"/admin">) {
  return (
    <>
      <PageHeader title="Empresas" description="Todas las empresas registradas en la plataforma." />
      <Suspense fallback={<Skeleton className="mb-8 h-28" />}>
        <Summary />
      </Suspense>
      <Suspense fallback={<Skeleton className="h-96" />}>
        <Companies searchParams={searchParams} />
      </Suspense>
    </>
  );
}

async function Summary() {
  let summary: PlatformOverview;
  try {
    summary = await adminJson<PlatformOverview>("overview");
  } catch (e) {
    return <ErrorCard message={adminErrorMessage(e)} />;
  }
  return (
    <div className="mb-8 grid grid-cols-2 gap-4 lg:grid-cols-4">
      <StatTile label="Empresas" value={formatNumber(summary.companies)} />
      <StatTile label="Activas" value={formatNumber(summary.active)} />
      <StatTile label="Suspendidas" value={formatNumber(summary.suspended)} />
      <StatTile
        label="Facturas live este mes"
        value={formatNumber(summary.invoices_this_month)}
        detail="Autorizadas, de todas las empresas"
      />
    </div>
  );
}

async function Companies({ searchParams }: { searchParams: PageProps<"/admin">["searchParams"] }) {
  const { q } = await searchParams;
  const search = typeof q === "string" ? q.slice(0, 100) : "";
  let companies: AdminCompany[];
  try {
    companies = await adminJson<AdminCompany[]>(`companies${search ? `?q=${encodeURIComponent(search)}` : ""}`);
  } catch (e) {
    return <ErrorCard message={adminErrorMessage(e)} />;
  }

  return (
    <Card className="overflow-hidden">
      {/* GET: the search stays in the URL and can be shared */}
      <form className="flex items-center gap-2 border-b border-border p-3" role="search">
        <Search className="ml-1 h-4 w-4 shrink-0 text-subtle" aria-hidden />
        <Input
          name="q"
          defaultValue={search}
          placeholder="Buscar por nombre o email"
          aria-label="Buscar empresas"
          className="h-8 border-transparent bg-transparent hover:border-transparent"
        />
      </form>
      {companies.length === 0 ? (
        <div className="flex flex-col items-center gap-2 px-6 py-16 text-center">
          <Building2 className="h-5 w-5 text-subtle" aria-hidden />
          <p className="text-sm font-medium">{search ? "Ninguna empresa coincide" : "Todavía no hay empresas"}</p>
        </div>
      ) : (
        // relative: the screen-reader-only text (sr-only) is absolutely positioned and without this it
        // escapes the horizontal scroll, widening the page on phones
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
              {companies.map((company) => (
                <tr key={company.id} className="align-top transition-colors hover:bg-surface-raised/60">
                  <td className="px-5 py-3">
                    <p className="font-medium text-foreground">{company.name}</p>
                    <p className="text-subtle">Alta {formatDate(company.created_at)}</p>
                  </td>
                  <td className="px-5 py-3">
                    <p className="text-foreground">{company.owner_name ?? "—"}</p>
                    <p className="text-subtle">
                      {company.owner_email ?? company.contact_email}
                      {!company.email_verified && <span className="ml-1.5 text-warning">· sin verificar</span>}
                    </p>
                  </td>
                  <td className="px-5 py-3">
                    <Badge tone={STATUSES[company.status].tone}>{STATUSES[company.status].label}</Badge>
                  </td>
                  <td className="px-5 py-3 text-right tabular-nums">
                    {formatNumber(company.invoices_this_month)}
                    <p className="text-subtle">{formatNumber(company.invoices_total)} en total</p>
                  </td>
                  <td className="px-5 py-3 text-right tabular-nums">{company.active_api_keys}</td>
                  <td className="whitespace-nowrap px-5 py-3 tabular-nums text-muted">
                    {company.last_login_at ? formatDateTime(company.last_login_at) : "Nunca"}
                  </td>
                  <td className="px-5 py-3 text-right">
                    {company.status !== "closed" && (
                      <CompanyActions id={company.id} name={company.name} suspended={company.status === "suspended"} />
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
