import { Reveal } from "@/components/ui/reveal";
import type { Metadata } from "next";
import { getMessages } from "@/lib/i18n/server";
import { Building2, Search } from "lucide-react";
import Link from "next/link";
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
      <Reveal fallback={<Skeleton className="mb-8 h-28" />}>
        <Summary />
      </Reveal>
      <Reveal fallback={<Skeleton className="h-96" />}>
        <Companies searchParams={searchParams} />
      </Reveal>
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
        <div>
          {/* Column titles, only where the companies sit in a single row */}
          <div className="hidden lg:grid-cols-[minmax(0,1.7fr)_6.5rem_minmax(0,1.25fr)_minmax(0,1.15fr)_7.5rem] gap-4 border-b border-border px-5 py-3 text-xs text-subtle lg:grid">
            <span>
              {c.columns.company} · {c.columns.owner}
            </span>
            <span>{c.columns.status}</span>
            <span>{c.columns.plan}</span>
            <span>{c.columns.activity}</span>
            <span className="sr-only">{c.columns.actions}</span>
          </div>
          <ul className="divide-y divide-border">
            {companies.map((company) => (
              <li
                key={company.id}
                className="grid grid-cols-1 gap-3 px-5 py-4 text-[13px] transition-colors hover:bg-surface-raised/60 sm:grid-cols-2 lg:grid-cols-[minmax(0,1.7fr)_6.5rem_minmax(0,1.25fr)_minmax(0,1.15fr)_7.5rem] lg:items-start lg:gap-4"
              >
                <div className="min-w-0 sm:col-span-2 lg:col-span-1">
                  <Link
                    href={`/admin/companies/${company.id}`}
                    className="block truncate font-medium text-foreground hover:underline"
                  >
                    {company.name}
                  </Link>
                  <p className="truncate text-muted">
                    {company.owner_name ?? "—"} · <span className="break-all">{company.owner_email ?? company.contact_email}</span>
                  </p>
                  <p className="text-xs text-subtle">
                    {c.signedUp(formatDate(company.created_at, locale))}
                    {!company.email_verified && <span className="ml-1.5 text-warning">{c.unverified}</span>}
                  </p>
                </div>
                <div>
                  <span className="mb-1 block text-xs text-subtle lg:hidden">{c.columns.status}</span>
                  <Badge tone={TONES[company.status]}>{c.statuses[company.status]}</Badge>
                </div>
                <div className="min-w-0">
                  <span className="mb-1 block text-xs text-subtle lg:hidden">{c.columns.plan}</span>
                  <PlanSelect id={company.id} name={company.name} plan={company.plan} quota={company.monthly_quota} />
                  <p className="mt-1 text-xs text-subtle">{t.admin.actions.perMonth(formatCount(company.monthly_quota, locale))}</p>
                </div>
                <div className="min-w-0 tabular-nums text-muted">
                  <span className="mb-1 block text-xs text-subtle lg:hidden">{c.columns.activity}</span>
                  <p>
                    <span className="text-foreground">{formatNumber(company.invoices_this_month, locale)}</span> {c.invoicesThisMonth}
                    <span className="text-subtle"> · {c.inTotal(formatNumber(company.invoices_total, locale))}</span>
                  </p>
                  <p>
                    {company.active_api_keys} {c.columns.keys.toLowerCase()}
                  </p>
                  <p className="text-xs text-subtle">
                    {c.columns.lastLogin}: {company.last_login_at ? formatDateTime(company.last_login_at, locale) : c.never}
                  </p>
                </div>
                <div className="sm:col-span-2 lg:col-span-1 lg:justify-self-end">
                  <Link
                    href={`/admin/companies/${company.id}`}
                    className="inline-flex h-8 items-center rounded-md border border-border px-3 text-[13px] text-muted transition-colors hover:border-border-strong hover:text-foreground"
                  >
                    {t.admin.detail.open}
                  </Link>
                </div>
              </li>
            ))}
          </ul>
        </div>
      )}
    </Card>
  );
}
