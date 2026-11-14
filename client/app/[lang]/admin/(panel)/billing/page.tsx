import type { Metadata } from "next";
import Link from "next/link";
import { ErrorCard } from "@/components/dashboard/error-card";
import { PageHeader } from "@/components/dashboard/page-header";
import { StatTile } from "@/components/dashboard/stat-tile";
import { Badge } from "@/components/ui/badge";
import { Card } from "@/components/ui/card";
import { Reveal } from "@/components/ui/reveal";
import { Skeleton } from "@/components/ui/skeleton";
import { adminErrorMessage, adminJson } from "@/lib/admin";
import { getMessages } from "@/lib/i18n/server";
import type { AdminBilling } from "@/lib/types";
import { formatDate, formatDay, formatMoney, formatNumber } from "@/lib/utils";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: t.admin.billing.title };
}

export default async function AdminBillingPage() {
  const { t } = await getMessages();
  return (
    <>
      <PageHeader title={t.admin.billing.title} description={t.admin.billing.description} />
      <Reveal fallback={<Skeleton className="h-[560px]" />}>
        <Billing />
      </Reveal>
    </>
  );
}

async function Billing() {
  const { t, locale } = await getMessages();
  const b = t.admin.billing;
  let billing: AdminBilling;
  try {
    billing = await adminJson<AdminBilling>("billing");
  } catch (e) {
    return <ErrorCard message={adminErrorMessage(e, t)} />;
  }
  const plans: Record<string, { name: string }> = t.marketing.pricing.plans;
  const plan = (code: string | null) => (code ? plans[code]?.name ?? code : "—");
  const active = billing.subscriptions.filter((s) => s.status === "active").length;
  const company = (id: string, name: string) => (
    <Link href={`/admin/companies/${id}`} className="font-medium text-foreground hover:underline">
      {name}
    </Link>
  );

  return (
    <div className="flex flex-col gap-6">
      <div className="grid grid-cols-2 gap-4 lg:grid-cols-4">
        <StatTile label={b.collected} value={formatMoney(billing.collected_this_month, locale)} />
        <StatTile label={b.activeSubscriptions} value={formatNumber(active, locale)} />
        <StatTile label={b.pendingOverages} value={formatNumber(billing.overages.length, locale)} />
        <StatTile label={b.grants} value={formatNumber(billing.grants.length, locale)} />
      </div>

      <Table title={b.subscriptions} empty={b.noSubscriptions} rows={billing.subscriptions.length}
        head={[b.columns.company, b.columns.plan, b.columns.status, b.columns.payer, b.columns.next]}>
        {billing.subscriptions.map((s) => (
          <tr key={s.company_id}>
            <td className="px-5 py-2.5">{company(s.company_id, s.company_name)}</td>
            <td className="px-5 py-2.5">
              {plan(s.plan)}
              {s.plan_at_period_end && <p className="text-xs text-subtle">{b.endsAt(plan(s.plan_at_period_end))}</p>}
            </td>
            <td className="px-5 py-2.5">
              <Badge tone={s.status === "active" ? "good" : s.status === "pending" ? "warning" : "neutral"}>
                {b.statuses[s.status] ?? s.status}
              </Badge>
            </td>
            <td className="px-5 py-2.5 text-muted">{s.payer_email}</td>
            <td className="whitespace-nowrap px-5 py-2.5 text-muted">{formatDate(s.period_end, locale)}</td>
          </tr>
        ))}
      </Table>

      <Table title={b.payments} empty={b.noPayments} rows={billing.payments.length}
        head={[b.columns.date, b.columns.company, b.columns.kind, b.columns.plan, b.columns.amount, b.columns.status]}>
        {billing.payments.map((p) => (
          <tr key={p.id}>
            <td className="whitespace-nowrap px-5 py-2.5 text-muted">{formatDate(p.created_at, locale)}</td>
            <td className="px-5 py-2.5">{company(p.company_id, p.company_name)}</td>
            <td className="px-5 py-2.5">{b.kinds[p.kind] ?? p.kind}</td>
            <td className="px-5 py-2.5">{plan(p.plan)}</td>
            <td className="whitespace-nowrap px-5 py-2.5 font-mono tabular-nums">{formatMoney(p.amount, locale)}</td>
            <td className="px-5 py-2.5 text-muted">{b.statuses[p.status] ?? p.status}</td>
          </tr>
        ))}
      </Table>

      <div className="grid gap-6 lg:grid-cols-2">
        <Table title={b.overages} empty={b.noOverages} rows={billing.overages.length}
          head={[b.columns.company, b.columns.period, b.columns.extra, b.columns.amount, b.columns.due]}>
          {billing.overages.map((o) => (
            <tr key={`${o.company_id}-${o.period}`}>
              <td className="px-5 py-2.5">{company(o.company_id, o.company_name)}</td>
              <td className="whitespace-nowrap px-5 py-2.5 text-muted">{o.period.slice(0, 7)}</td>
              <td className="px-5 py-2.5 tabular-nums">{o.extra_invoices}</td>
              <td className="whitespace-nowrap px-5 py-2.5 font-mono tabular-nums">{formatMoney(o.amount, locale)}</td>
              <td className="whitespace-nowrap px-5 py-2.5 text-muted">{formatDate(o.due_at, locale)}</td>
            </tr>
          ))}
        </Table>

        <Table title={b.grants} empty={b.noGrants} rows={billing.grants.length}
          head={[b.columns.company, b.columns.plan, b.columns.until]}>
          {billing.grants.map((g) => (
            <tr key={g.company_id}>
              <td className="px-5 py-2.5">{company(g.company_id, g.company_name)}</td>
              <td className="px-5 py-2.5">{plan(g.plan)}</td>
              {/* Stored as the end of that day: the day shown is the last one included */}
              <td className="whitespace-nowrap px-5 py-2.5 text-muted">
                {formatDay(new Date(Date.parse(g.until) - 86_400_000).toISOString(), locale)}
              </td>
            </tr>
          ))}
        </Table>
      </div>
    </div>
  );
}

function Table({
  title,
  empty,
  rows,
  head,
  children,
}: {
  title: string;
  empty: string;
  rows: number;
  head: string[];
  children: React.ReactNode;
}) {
  return (
    <Card className="overflow-hidden">
      <h2 className="border-b border-border px-5 py-3 text-sm font-semibold">{title}</h2>
      {rows === 0 ? (
        <p className="px-5 py-8 text-center text-[13px] text-muted">{empty}</p>
      ) : (
        <div className="table-scroll">
          <table className="w-full min-w-[560px] text-left text-[13px]">
            <thead className="border-b border-border text-xs text-subtle">
              <tr>
                {head.map((h) => (
                  <th key={h} className="px-5 py-2.5 font-medium">
                    {h}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody className="divide-y divide-border">{children}</tbody>
          </table>
        </div>
      )}
    </Card>
  );
}
