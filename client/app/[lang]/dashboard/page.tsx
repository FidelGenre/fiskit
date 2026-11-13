import { Suspense } from "react";
import type { Metadata } from "next";
import { getMessages } from "@/lib/i18n/server";
import Link from "next/link";
import { AlertTriangle, ArrowRight, CircleCheck, CircleDashed, FileText, Plus, Users, Wallet } from "lucide-react";
import { PageHeader } from "@/components/dashboard/page-header";
import { QuotaMeter } from "@/components/dashboard/quota-meter";
import { ErrorCard } from "@/components/dashboard/error-card";
import { OnboardingTour } from "@/components/dashboard/onboarding-tour";
import { Badge } from "@/components/ui/badge";
import { Card } from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { backendJson, errorMessage } from "@/lib/backend";
import { currentEnvironment } from "@/lib/environment";
import type { Credential, InvoicePage, InvoiceRow, IssuerProfile, MonthBilling, Summary } from "@/lib/types";
import { cn, formatDate, formatMoney, formatNumber } from "@/lib/utils";
import type { Locale } from "@/lib/i18n/locales";
import type { Messages } from "@/lib/i18n/messages";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: t.overview.title };
}

/**
 * Home: first what anyone who invoices wants to know (how much this month, who owes what, the latest
 * invoices, what is left to set up), and below it the technical part for those who integrate by API.
 */
export default async function OverviewPage() {
  const { t } = await getMessages();
  return (
    <>
      <PageHeader
        title={t.overview.title}
        description={t.overview.description}
        action={
          <Link
            href="/dashboard/invoices/new"
            data-tour="new-invoice"
            className="inline-flex h-9 items-center gap-2 rounded-md bg-foreground px-4 text-sm font-medium text-background hover:bg-foreground/90"
          >
            <Plus className="h-4 w-4" aria-hidden />
            {t.overview.billing.newInvoice}
          </Link>
        }
      />
      <Suspense fallback={<OverviewSkeleton />}>
        <Overview />
      </Suspense>
    </>
  );
}

async function Overview() {
  const [environment, { locale, t }] = await Promise.all([currentEnvironment(), getMessages()]);
  let summary: Summary, billing: MonthBilling, recent: InvoicePage, credentials: Credential[];
  let profile: IssuerProfile | null;
  try {
    [summary, billing, recent, credentials, profile] = await Promise.all([
      backendJson<Summary>(`dashboard/summary?environment=${environment}`),
      backendJson<MonthBilling>(`dashboard/billing?environment=${environment}`),
      backendJson<InvoicePage>(`dashboard/invoices?environment=${environment}&page=0`),
      // Only the setup ticks use these: if they fail, the rest of the page still shows
      backendJson<Credential[]>("credentials").catch(() => [] as Credential[]),
      backendJson<IssuerProfile>("documents/issuer-profile").catch(() => null),
    ]);
  } catch (e) {
    return <ErrorCard message={errorMessage(e, t)} />;
  }

  const b = t.overview.billing;
  const hasCertificate = credentials.some((c) => c.environment === environment && c.status === "active");
  const hasProfile = Boolean(profile?.legal_name);

  return (
    <div className="flex flex-col gap-10">
      <section className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <div data-tour="billing" className="grid grid-cols-1 gap-4 sm:col-span-2 sm:grid-cols-2 lg:col-span-4 lg:grid-cols-4">
        <BillingTile
          icon={FileText}
          label={b.month}
          value={formatMoney(billing.month_amount, locale)}
          detail={b.monthInvoices(billing.month_invoices)}
          href="/dashboard/invoices"
        />
        <BillingTile
          icon={Wallet}
          label={b.owed}
          value={formatMoney(billing.unpaid_amount, locale)}
          detail={b.owedCount(billing.unpaid)}
          href="/dashboard/invoices?collection=unpaid"
        />
        <BillingTile
          icon={AlertTriangle}
          label={b.overdue}
          value={formatMoney(billing.overdue_amount, locale)}
          detail={b.overdueCount(billing.overdue)}
          href="/dashboard/invoices?collection=overdue"
          alert={billing.overdue > 0}
        />
        <BillingTile
          icon={Users}
          label={b.customers}
          value={formatNumber(billing.customers, locale)}
          detail={b.customersHelp}
          href="/dashboard/customers"
        />
        </div>

        <Recent invoices={recent.invoices.slice(0, 6)} locale={locale} t={t} />

        <div className="flex flex-col gap-4">
          <Setup
            t={t}
            steps={[
              { done: hasCertificate, text: t.overview.connectStep(environment === "live"), href: "/dashboard/connect" },
              { done: hasProfile, text: t.overview.companyStep, href: "/dashboard/company#invoice-details" },
            ]}
          />
          <div className="-mt-2 px-1">
            <OnboardingTour restartLabel={t.tour.restart} />
          </div>
          <QuotaMeter used={summary.invoices_authorized} quota={summary.monthly_quota} plan={summary.plan} environment={environment} />
        </div>
      </section>

    </div>
  );
}

function BillingTile({
  icon: Icon,
  label,
  value,
  detail,
  href,
  alert,
}: {
  icon: typeof FileText;
  label: string;
  value: string;
  detail: string;
  href: string;
  alert?: boolean;
}) {
  return (
    <Link href={href} className="group">
      <Card className={cn("flex h-full flex-col p-5 transition-colors group-hover:border-border-strong", alert && "border-critical/40")}>
        <p className="flex items-center gap-2 text-[13px] text-muted">
          <Icon className={cn("h-4 w-4", alert ? "text-critical" : "text-subtle")} aria-hidden />
          {label}
        </p>
        <p className="mt-3 font-mono text-2xl font-semibold tracking-tight tabular-nums">{value}</p>
        <p className={cn("mt-1.5 text-xs", alert ? "text-critical" : "text-subtle")}>{detail}</p>
      </Card>
    </Link>
  );
}

/** The latest vouchers of the environment, each opening its detail. */
function Recent({ invoices, locale, t }: { invoices: InvoiceRow[]; locale: Locale; t: Messages }) {
  const b = t.overview.billing;
  const statuses: Record<string, string> = t.logs.statuses;
  return (
    <Card className="overflow-hidden sm:col-span-2 lg:col-span-3">
      <div className="flex items-center justify-between border-b border-border px-5 py-3">
        <p className="text-[13px] font-medium">{b.recent}</p>
        <Link href="/dashboard/invoices" className="text-[13px] text-muted hover:text-foreground">
          {b.seeAll} →
        </Link>
      </div>
      {invoices.length === 0 ? (
        <div className="flex flex-col items-center gap-2 px-6 py-12 text-center">
          <p className="text-sm text-muted">{b.empty}</p>
          <Link href="/dashboard/invoices/new" className="text-sm font-medium text-foreground underline-offset-4 hover:underline">
            {b.emptyAction} →
          </Link>
        </div>
      ) : (
        <ul className="divide-y divide-border">
          {invoices.map((invoice) => {
            const letter = invoice.voucher_type.slice(-1).toUpperCase();
            const kind = invoice.voucher_type.slice(0, -2) as "invoice" | "credit_note" | "debit_note";
            const number = `${String(invoice.point_of_sale).padStart(4, "0")}-${invoice.number === null ? "…" : String(invoice.number).padStart(8, "0")}`;
            return (
              <li key={invoice.id}>
                <Link href={`/dashboard/invoices/${invoice.id}`} className="flex items-center gap-3 px-5 py-3 text-[13px] hover:bg-surface-raised/60">
                  <span className="min-w-0 flex-1">
                    <span className="block truncate text-foreground">
                      {invoice.receiver_name ?? (invoice.receiver_document_type === "final_consumer" ? t.invoices.finalConsumer : invoice.receiver_document_number)}
                    </span>
                    <span className="block truncate text-xs text-muted">
                      {t.invoices.kinds[kind]} {letter} <span className="font-mono">{number}</span> · {formatDate(`${invoice.date}T12:00:00Z`, locale)}
                    </span>
                  </span>
                  <span className="text-right">
                    <span className="block font-mono tabular-nums text-foreground">{formatMoney(invoice.total, locale, invoice.currency)}</span>
                    {invoice.status !== "authorized" ? (
                      <span className="text-xs text-critical">{statuses[invoice.status] ?? invoice.status}</span>
                    ) : invoice.cancelled ? (
                      <Badge tone="critical">{t.invoices.note.cancelled}</Badge>
                    ) : invoice.collection && !invoice.collection.paid_at ? (
                      <span className="text-xs text-warning">{t.invoices.collection.unpaid}</span>
                    ) : null}
                  </span>
                </Link>
              </li>
            );
          })}
        </ul>
      )}
    </Card>
  );
}

function Setup({ steps, t, className }: { steps: { done: boolean; text: string; href: string }[]; t: Messages; className?: string }) {
  return (
    <Card className={cn("p-5", className)}>
      <p className="text-[13px] text-muted">{t.overview.setup}</p>
      <ul className="mt-3 divide-y divide-border">
        {steps.map((step) => (
          <li key={step.href}>
            <Link href={step.href} className="group flex items-center gap-3 py-2.5 text-sm">
              {step.done ? (
                <CircleCheck className="h-4 w-4 shrink-0 text-good" aria-label={t.overview.complete} />
              ) : (
                <CircleDashed className="h-4 w-4 shrink-0 text-subtle" aria-label={t.overview.pending} />
              )}
              <span className={step.done ? "text-muted line-through decoration-subtle" : ""}>{step.text}</span>
              <ArrowRight className="ml-auto h-4 w-4 shrink-0 text-subtle transition-transform group-hover:translate-x-0.5 group-hover:text-foreground" />
            </Link>
          </li>
        ))}
      </ul>
    </Card>
  );
}

function OverviewSkeleton() {
  return (
    <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
      <Skeleton className="h-32" />
      <Skeleton className="h-32" />
      <Skeleton className="h-32" />
      <Skeleton className="h-32" />
      <Skeleton className="h-80 sm:col-span-2 lg:col-span-3" />
      <Skeleton className="h-80" />
    </div>
  );
}
