import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { ArrowLeft } from "lucide-react";
import { CompanyActions } from "@/components/admin/company-actions";
import { GrantPlanForm } from "@/components/admin/grant-plan-form";
import { PlanSelect } from "@/components/admin/plan-select";
import { RemoveCompany } from "@/components/admin/remove-company";
import { SupportActions } from "@/components/admin/support-actions";
import { ErrorCard } from "@/components/dashboard/error-card";
import { Badge } from "@/components/ui/badge";
import { Card } from "@/components/ui/card";
import { Reveal } from "@/components/ui/reveal";
import { Skeleton } from "@/components/ui/skeleton";
import { BackendError } from "@/lib/backend";
import { adminErrorMessage, adminFetch, AdminSessionExpiredError } from "@/lib/admin";
import { getMessages } from "@/lib/i18n/server";
import { formatCount } from "@/lib/plans";
import type { AdminCompanyDetail } from "@/lib/types";
import { formatDate, formatDateTime, formatDay, formatMoney, formatNumber } from "@/lib/utils";

// The admin layout reads the path: a company's page is rendered per request
export const instant = false;

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: t.admin.companies.title };
}

const STATUS_TONES = { active: "good", suspended: "critical", closed: "neutral" } as const;
const INVOICE_TONES: Record<string, "neutral" | "good" | "warning" | "critical" | "accent"> = {
  pending: "neutral",
  processing: "accent",
  authorized: "good",
  rejected: "critical",
  reconciling: "warning",
  failed: "critical",
};

export default async function AdminCompanyPage({ params }: PageProps<"/[lang]/admin/companies/[id]">) {
  const { t } = await getMessages();
  return (
    <>
      <Link
        href="/admin"
        className="mb-4 inline-flex items-center gap-1.5 text-[13px] text-muted hover:text-foreground"
      >
        <ArrowLeft className="h-3.5 w-3.5" aria-hidden />
        {t.admin.detail.back}
      </Link>
      <Reveal fallback={<Skeleton className="h-[640px]" />}>
        <Detail params={params} />
      </Reveal>
    </>
  );
}

async function load(id: string): Promise<AdminCompanyDetail | null> {
  const { t } = await getMessages();
  if (!/^[0-9a-f-]{36}$/.test(id)) return null;
  let response: Response;
  try {
    response = await adminFetch(`companies/${id}`);
  } catch {
    throw new BackendError(t.common.backendUnreachable);
  }
  if (response.status === 401) throw new AdminSessionExpiredError(t.common.adminSessionExpired);
  if (response.status === 404) return null;
  if (!response.ok) throw new BackendError(t.common.backendResponded(response.status));
  return (await response.json()) as AdminCompanyDetail;
}

async function Detail({ params }: { params: Promise<{ id: string }> }) {
  const [{ id }, { t, locale }] = await Promise.all([params, getMessages()]);
  const d = t.admin.detail;
  const c = t.admin.companies;
  let detail: AdminCompanyDetail | null;
  try {
    detail = await load(id);
  } catch (e) {
    return <ErrorCard message={adminErrorMessage(e, t)} />;
  }
  if (!detail) notFound();
  const company = detail.company;
  const closed = company.status === "closed";
  const statuses: Record<string, string> = t.logs.statuses;
  const today = new Date();
  const inAMonth = new Date(today.getTime() + 30 * 86_400_000).toISOString().slice(0, 10);
  const tomorrow = new Date(today.getTime() + 86_400_000).toISOString().slice(0, 10);

  return (
    <div className="flex flex-col gap-6">
      <header className="flex flex-wrap items-start justify-between gap-4">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-2">
            <h1 className="truncate text-2xl font-semibold tracking-tight">{company.name}</h1>
            <Badge tone={STATUS_TONES[company.status]}>{c.statuses[company.status]}</Badge>
          </div>
          <p className="mt-1 text-[13px] text-muted">
            {company.owner_name ?? "—"} · <span className="break-all">{company.owner_email ?? company.contact_email}</span>
          </p>
          <p className="mt-0.5 text-xs text-subtle">
            {d.signedUp} {formatDate(company.created_at, locale)} · {d.lastLogin}:{" "}
            {company.last_login_at ? formatDateTime(company.last_login_at, locale) : c.never} · {d.keys}: {company.active_api_keys}
          </p>
        </div>
        {!closed && (
          <CompanyActions id={company.id} name={company.name} suspended={company.status === "suspended"} />
        )}
      </header>
      {closed && <p className="text-[13px] text-muted">{d.closedNote}</p>}

      <div className="grid gap-6 lg:grid-cols-2">
        {/* Support and plan */}
        {!closed && (
          <Section title={d.support} help={d.supportHelp}>
            <p className="mb-3 text-[13px]">
              <Badge tone={company.email_verified ? "good" : "warning"}>
                {company.email_verified ? d.verified : d.unverified}
              </Badge>
            </p>
            <SupportActions id={company.id} verified={company.email_verified} />
          </Section>
        )}
        {!closed && (
          <Section title={d.plan}>
            <div className="flex flex-col gap-4">
              <div>
                <PlanSelect id={company.id} name={company.name} plan={company.plan} quota={company.monthly_quota} />
                <p className="mt-1 text-xs text-subtle">
                  {t.admin.actions.perMonth(formatCount(company.monthly_quota, locale))}
                  {detail.plan_granted_until && (
                    <span className="ml-1.5 text-accent">· {d.grantedUntil(formatDay(new Date(Date.parse(detail.plan_granted_until) - 86_400_000).toISOString(), locale))}</span>
                  )}
                </p>
              </div>
              <GrantPlanForm id={company.id} defaultUntil={inAMonth} minDate={tomorrow} />
            </div>
          </Section>
        )}

        <Section title={d.profile}>
          {detail.profile ? (
            <dl className="grid gap-1.5 text-[13px]">
              <Fact label={c.columns.company}>{detail.profile.legal_name}</Fact>
              <Fact label={d.vatLabel}>{d.vat[detail.profile.vat_condition] ?? detail.profile.vat_condition}</Fact>
              <Fact label={d.address}>{detail.profile.address}</Fact>
              {detail.profile.activity_start && (
                <Fact label={d.activityStart}>{formatDay(detail.profile.activity_start, locale)}</Fact>
              )}
            </dl>
          ) : (
            <Empty>{d.noProfile}</Empty>
          )}
        </Section>

        <Section title={d.connections}>
          {detail.connections.length === 0 ? (
            <Empty>{d.noConnections}</Empty>
          ) : (
            <ul className="flex flex-col gap-2 text-[13px]">
              {detail.connections.map((connection, index) => (
                <li key={index} className="flex flex-wrap items-center gap-2">
                  <Badge tone={connection.status === "active" ? "good" : "neutral"}>
                    {d.connectionStatuses[connection.status] ?? connection.status}
                  </Badge>
                  <span>{d.kinds[connection.kind] ?? connection.kind}</span>
                  <EnvironmentTag environment={connection.environment} />
                  <span className="text-xs text-subtle">
                    {formatDate(connection.created_at, locale)}
                    {connection.valid_until && ` · ${d.expires(formatDate(connection.valid_until, locale))}`}
                  </span>
                </li>
              ))}
            </ul>
          )}
        </Section>
      </div>

      <Section title={d.invoices}>
        <div className="mb-4 grid grid-cols-2 gap-3 sm:grid-cols-4">
          <Count label={d.liveAuthorized} value={formatNumber(detail.counts.live_authorized, locale)} />
          <Count label={d.liveRejected} value={formatNumber(detail.counts.live_rejected, locale)} bad={detail.counts.live_rejected > 0} />
          <Count label={d.testAuthorized} value={formatNumber(detail.counts.test_authorized, locale)} />
          <Count label={d.testRejected} value={formatNumber(detail.counts.test_rejected, locale)} />
        </div>
        {detail.invoices.length === 0 ? (
          <Empty>{d.noInvoices}</Empty>
        ) : (
          <ul className="divide-y divide-border border-t border-border text-[13px]">
            {detail.invoices.map((invoice) => {
              const letter = invoice.voucher_type.slice(-1).toUpperCase();
              const kind = invoice.voucher_type.slice(0, -2) as "invoice" | "credit_note" | "debit_note";
              const pos = String(invoice.point_of_sale).padStart(4, "0");
              return (
                <li key={invoice.id} className="flex flex-wrap items-start justify-between gap-x-4 gap-y-1 py-2.5">
                  <div className="min-w-0">
                    <p>
                      {t.invoices.kinds[kind]} {letter}
                      <span className="ml-2 font-mono text-muted">
                        {pos}-{invoice.number === null ? "…" : String(invoice.number).padStart(8, "0")}
                      </span>
                      <EnvironmentTag environment={invoice.environment} />
                    </p>
                    <p className="text-xs text-subtle">{formatDateTime(invoice.created_at, locale)}</p>
                    {invoice.error && <p className="mt-0.5 max-w-xl text-xs text-critical">{invoice.error}</p>}
                  </div>
                  <div className="flex items-center gap-3">
                    <span className="font-mono tabular-nums">{formatMoney(invoice.total, locale)}</span>
                    <Badge tone={INVOICE_TONES[invoice.status] ?? "neutral"}>{statuses[invoice.status] ?? invoice.status}</Badge>
                  </div>
                </li>
              );
            })}
          </ul>
        )}
      </Section>

      <div className="grid gap-6 lg:grid-cols-2">
        <Section title={d.billing}>
          {detail.subscription ? (
            <p className="mb-3 text-[13px]">
              <Badge tone={detail.subscription.status === "active" ? "good" : "neutral"}>
                {t.admin.billing.statuses[detail.subscription.status] ?? detail.subscription.status}
              </Badge>
              <span className="ml-2">{planName(detail.subscription.plan, t)}</span>
              <span className="ml-2 text-xs text-subtle">
                {detail.subscription.payer_email}
                {detail.subscription.period_end && ` · ${d.periodEnd(formatDate(detail.subscription.period_end, locale))}`}
              </span>
            </p>
          ) : (
            <Empty>{d.noSubscription}</Empty>
          )}
          {detail.payments.length === 0 ? (
            <Empty>{d.noPayments}</Empty>
          ) : (
            <ul className="divide-y divide-border border-t border-border text-[13px]">
              {detail.payments.map((payment) => (
                <li key={payment.id} className="flex items-center justify-between gap-3 py-2">
                  <span>
                    {t.admin.billing.kinds[payment.kind] ?? payment.kind} · {planName(payment.plan, t)}
                    <span className="ml-2 text-xs text-subtle">{formatDate(payment.created_at, locale)}</span>
                  </span>
                  <span className="font-mono tabular-nums">{formatMoney(payment.amount, locale)}</span>
                </li>
              ))}
            </ul>
          )}
          {detail.overages.length > 0 && (
            <ul className="mt-3 flex flex-col gap-1 text-[13px]">
              {detail.overages.map((overage) => (
                <li key={overage.period} className="flex justify-between gap-3">
                  <span>
                    {t.admin.billing.kinds.overage} {overage.period.slice(0, 7)} · {overage.extra_invoices}
                  </span>
                  <span className="font-mono tabular-nums">
                    {formatMoney(overage.amount, locale)}{" "}
                    <span className="text-xs text-subtle">{t.admin.billing.statuses[overage.status] ?? overage.status}</span>
                  </span>
                </li>
              ))}
            </ul>
          )}
        </Section>

        <Section title={d.activity}>
          {detail.activity.length === 0 ? (
            <Empty>{d.noActivity}</Empty>
          ) : (
            <ul className="flex flex-col gap-2 text-[13px]">
              {detail.activity.map((action) => (
                <li key={action.id}>
                  <span>{t.admin.activity.actions[action.action] ?? action.action}</span>
                  {action.details && <span className="ml-1.5 text-muted">· {action.details}</span>}
                  <p className="text-xs text-subtle">
                    {formatDateTime(action.created_at, locale)} · {action.admin_email}
                  </p>
                </li>
              ))}
            </ul>
          )}
        </Section>
      </div>

      {!closed && (
        <Card className="border-critical/40 p-5">
          <h2 className="mb-3 text-xs font-medium uppercase tracking-wider text-critical">{d.danger}</h2>
          <RemoveCompany id={company.id} name={company.name} removal={detail.removal} />
        </Card>
      )}
    </div>
  );
}

function planName(code: string, t: Awaited<ReturnType<typeof getMessages>>["t"]) {
  const plans: Record<string, { name: string }> = t.marketing.pricing.plans;
  return plans[code]?.name ?? code;
}

function Section({ title, help, children }: { title: string; help?: string; children: React.ReactNode }) {
  return (
    <Card className="p-5">
      <h2 className="text-sm font-semibold">{title}</h2>
      {help && <p className="mt-0.5 text-xs text-subtle">{help}</p>}
      <div className="mt-3">{children}</div>
    </Card>
  );
}

function Fact({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <div className="grid grid-cols-[9rem_minmax(0,1fr)] gap-2">
      <dt className="text-subtle">{label}</dt>
      <dd className="break-words">{children}</dd>
    </div>
  );
}

function Count({ label, value, bad }: { label: string; value: string; bad?: boolean }) {
  return (
    <div className="rounded-lg border border-border px-3 py-2">
      <p className="text-xs text-subtle">{label}</p>
      <p className={`mt-0.5 text-lg font-semibold tabular-nums ${bad ? "text-critical" : ""}`}>{value}</p>
    </div>
  );
}

function Empty({ children }: { children: React.ReactNode }) {
  return <p className="text-[13px] text-muted">{children}</p>;
}

function EnvironmentTag({ environment }: { environment: string }) {
  return environment === "test" ? (
    <span className="ml-2 rounded border border-warning/40 px-1.5 py-0.5 text-[10px] uppercase text-warning">test</span>
  ) : null;
}
