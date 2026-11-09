import { Suspense } from "react";
import type { Metadata } from "next";
import { getMessages } from "@/lib/i18n/server";
import { Building2, Search } from "lucide-react";
import { CompanyActions } from "@/components/admin/company-actions";
import { PlanSelect } from "@/components/admin/plan-select";
import { formatCount } from "@/lib/plans";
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

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: t.admin.companies.title };
}

const TONES = { active: "good", suspended: "critical", closed: "neutral" } as const;

export default async function AdminCompaniesPage({ searchParams }: PageProps<"/[lang]/admin">) {
  const { t } = await getMessages();
  return (
    <>
      <PageHeader title={t.admin.companies.title} description={t.admin.companies.description} />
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
  const { locale, t } = await getMessages();
  const c = t.admin.companies;
  let summary: PlatformOverview;
  try {
    summary = await adminJson<PlatformOverview>("overview");
  } catch (e) {
    return <ErrorCard message={adminErrorMessage(e, t)} />;
  }
  return (
    <div className="mb-8 grid grid-cols-2 gap-4 lg:grid-cols-4">
      <StatTile label={c.total} value={formatNumber(summary.companies, locale)} />
      <StatTile label={c.active} value={formatNumber(summary.active, locale)} />
      <StatTile label={c.suspended} value={formatNumber(summary.suspended, locale)} />
      <StatTile
        label={c.liveInvoices}
        value={formatNumber(summary.invoices_this_month, locale)}
        detail={c.liveInvoicesDetail}
      />
    </div>
  );
}

async function Companies({ searchParams }: { searchParams: PageProps<"/[lang]/admin">["searchParams"] }) {
  const [{ q }, { locale, t }] = await Promise.all([searchParams, getMessages()]);
  const c = t.admin.companies;
  const search = typeof q === "string" ? q.slice(0, 100) : "";
  let companies: AdminCompany[];
  try {
    companies = await adminJson<AdminCompany[]>(`companies${search ? `?q=${encodeURIComponent(search)}` : ""}`);
  } catch (e) {
    return <ErrorCard message={adminErrorMessage(e, t)} />;
  }

  return (
    <Card className="overflow-hidden">
      {/* GET: the search stays in the URL and can be shared */}
      <form className="flex items-center gap-2 border-b border-border p-3" role="search">
        <Search className="ml-1 h-4 w-4 shrink-0 text-subtle" aria-hidden />
        <Input
          name="q"
          defaultValue={search}
          placeholder={c.searchPlaceholder}
          aria-label={c.searchLabel}
          className="h-8 border-transparent bg-transparent hover:border-transparent"
        />
      </form>
      {companies.length === 0 ? (
        <div className="flex flex-col items-center gap-2 px-6 py-16 text-center">
          <Building2 className="h-5 w-5 text-subtle" aria-hidden />
          <p className="text-sm font-medium">{search ? c.noMatch : c.empty}</p>
        </div>
      ) : (
        // relative: the screen-reader-only text (sr-only) is absolutely positioned and without this it
        // escapes the horizontal scroll, widening the page on phones
        <div className="relative overflow-x-auto">
          <table className="w-full min-w-[860px] text-left text-[13px]">
            <thead className="border-b border-border text-xs text-subtle">
              <tr>
                <th className="px-5 py-3 font-medium">{c.columns.company}</th>
                <th className="px-5 py-3 font-medium">{c.columns.owner}</th>
                <th className="px-5 py-3 font-medium">{c.columns.status}</th>
                <th className="px-5 py-3 font-medium">{c.columns.plan}</th>
                <th className="px-5 py-3 text-right font-medium">{c.columns.monthInvoices}</th>
                <th className="px-5 py-3 text-right font-medium">{c.columns.keys}</th>
                <th className="px-5 py-3 font-medium">{c.columns.lastLogin}</th>
                <th className="px-5 py-3 font-medium">
                  <span className="sr-only">{c.columns.actions}</span>
                </th>
              </tr>
            </thead>
            <tbody className="divide-y divide-border">
              {companies.map((company) => (
                <tr key={company.id} className="align-top transition-colors hover:bg-surface-raised/60">
                  <td className="px-5 py-3">
                    <p className="font-medium text-foreground">{company.name}</p>
                    <p className="text-subtle">{c.signedUp(formatDate(company.created_at, locale))}</p>
                  </td>
                  <td className="px-5 py-3">
                    <p className="text-foreground">{company.owner_name ?? "—"}</p>
                    <p className="text-subtle">
                      {company.owner_email ?? company.contact_email}
                      {!company.email_verified && <span className="ml-1.5 text-warning">{c.unverified}</span>}
                    </p>
                  </td>
                  <td className="px-5 py-3">
                    <Badge tone={TONES[company.status]}>{c.statuses[company.status]}</Badge>
                  </td>
                  <td className="px-5 py-3">
                    <PlanSelect id={company.id} name={company.name} plan={company.plan} quota={company.monthly_quota} />
                    <p className="mt-1 text-subtle">{t.admin.actions.perMonth(formatCount(company.monthly_quota, locale))}</p>
                  </td>
                  <td className="px-5 py-3 text-right tabular-nums">
                    {formatNumber(company.invoices_this_month, locale)}
                    <p className="text-subtle">{c.inTotal(formatNumber(company.invoices_total, locale))}</p>
                  </td>
                  <td className="px-5 py-3 text-right tabular-nums">{company.active_api_keys}</td>
                  <td className="whitespace-nowrap px-5 py-3 tabular-nums text-muted">
                    {company.last_login_at ? formatDateTime(company.last_login_at, locale) : c.never}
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
