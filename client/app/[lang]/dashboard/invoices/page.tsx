import { Reveal } from "@/components/ui/reveal";
import type { Metadata } from "next";
import Link from "next/link";
import { Download, FileText, Plus, Search } from "lucide-react";
import { getMessages } from "@/lib/i18n/server";
import { PageHeader } from "@/components/dashboard/page-header";
import { ErrorCard } from "@/components/dashboard/error-card";
import { EmailInvoiceButton } from "@/components/dashboard/email-invoice-button";
import { CollectionCell } from "@/components/dashboard/collection-cell";
import { NoteButton } from "@/components/dashboard/note-button";
import { ExportMonth } from "@/components/dashboard/export-month";
import { LiveRefresh } from "@/components/dashboard/live-refresh";
import { RowTransition } from "@/components/dashboard/row-transition";
import { Badge } from "@/components/ui/badge";
import { Card } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Skeleton, TableSkeleton } from "@/components/ui/skeleton";
import { backendJson, errorMessage } from "@/lib/backend";
import { currentEnvironment } from "@/lib/environment";
import type {
  Environment,
  InvoicePage,
  InvoiceRow,
  IssuerProfile,
  MonthBilling,
} from "@/lib/types";
import {
  cn,
  formatCuit,
  formatDate,
  formatDateTime,
  formatMoney,
} from "@/lib/utils";
import type { Locale } from "@/lib/i18n/locales";
import type { Messages } from "@/lib/i18n/messages";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: t.invoices.title };
}

const TONES: Record<
  string,
  "neutral" | "good" | "warning" | "critical" | "accent"
> = {
  pending: "neutral",
  processing: "accent",
  authorized: "good",
  rejected: "critical",
  reconciling: "warning",
  failed: "critical",
};

type Filters = Record<string, string | string[] | undefined>;

export default function InvoicesPage({
  searchParams,
}: {
  searchParams: Promise<Record<string, string | string[] | undefined>>;
}) {
  return (
    <>
      <Reveal fallback={<Skeleton className="h-24" />}>
        <Header />
      </Reveal>
      <Reveal fallback={<TableSkeleton columns={6} />}>
        <List searchParams={searchParams as Promise<Filters>} />
      </Reveal>
    </>
  );
}

async function Header() {
  const [{ t }, environment] = await Promise.all([
    getMessages(),
    currentEnvironment(),
  ]);
  return (
    <PageHeader
      title={t.invoices.title}
      description={t.invoices.description}
      action={
        <div className="flex flex-wrap items-start gap-2">
          <ExportMonth environment={environment} />
          <Link
            href="/dashboard/invoices/new"
            className="inline-flex h-9 items-center gap-2 rounded-md bg-foreground px-4 text-sm font-medium text-background shadow-[0_0_0_1px_rgb(255_255_255/0.08),0_1px_2px_rgb(0_0_0/0.4)] hover:bg-foreground/90"
          >
            <Plus className="h-4 w-4" aria-hidden />
            {t.invoices.newInvoice.button}
          </Link>
        </div>
      }
    />
  );
}

function one(value: string | string[] | undefined) {
  return Array.isArray(value) ? value[0] : value;
}

async function List({ searchParams }: { searchParams: Promise<Filters> }) {
  const [environment, { locale, t }, raw] = await Promise.all([
    currentEnvironment(),
    getMessages(),
    searchParams,
  ]);
  const filters = {
    q: one(raw.q)?.trim() ?? "",
    status: one(raw.status) ?? "",
    from: one(raw.from) ?? "",
    to: one(raw.to) ?? "",
    page: Math.max(0, Number(one(raw.page)) || 0),
    collection: ["unpaid", "overdue", "paid"].includes(
      one(raw.collection) ?? "",
    )
      ? (one(raw.collection) as string)
      : "",
  };
  const query = new URLSearchParams({
    environment,
    page: String(filters.page),
  });
  if (filters.q) query.set("q", filters.q);
  if (filters.status) query.set("status", filters.status);
  if (/^\d{4}-\d{2}-\d{2}$/.test(filters.from)) query.set("from", filters.from);
  if (/^\d{4}-\d{2}-\d{2}$/.test(filters.to)) query.set("to", filters.to);
  if (filters.collection) query.set("collection", filters.collection);

  let result: InvoicePage;
  let profile: IssuerProfile | null;
  let billing: MonthBilling | null;
  try {
    [result, profile, billing] = await Promise.all([
      backendJson<InvoicePage>(`dashboard/invoices?${query}`),
      backendJson<IssuerProfile>("documents/issuer-profile").catch(() => null),
      backendJson<MonthBilling>(
        `dashboard/billing?environment=${environment}`,
      ).catch(() => null),
    ]);
  } catch (e) {
    return <ErrorCard message={errorMessage(e, t)} />;
  }
  const filtered = Boolean(
    filters.q ||
    filters.status ||
    filters.from ||
    filters.to ||
    filters.collection,
  );
  // Today in Argentina, to tell which unpaid invoices are overdue
  const today = new Intl.DateTimeFormat("en-CA", {
    timeZone: "America/Argentina/Buenos_Aires",
  }).format(new Date());
  const tabLink = (collection: string) => {
    const next = new URLSearchParams();
    if (filters.q) next.set("q", filters.q);
    if (filters.status) next.set("status", filters.status);
    if (filters.from) next.set("from", filters.from);
    if (filters.to) next.set("to", filters.to);
    if (collection) next.set("collection", collection);
    const text = next.toString();
    return text ? `/dashboard/invoices?${text}` : "/dashboard/invoices";
  };
  const pageLink = (page: number) => {
    const next = new URLSearchParams();
    if (filters.q) next.set("q", filters.q);
    if (filters.status) next.set("status", filters.status);
    if (filters.from) next.set("from", filters.from);
    if (filters.to) next.set("to", filters.to);
    if (filters.collection) next.set("collection", filters.collection);
    if (page > 0) next.set("page", String(page));
    const text = next.toString();
    return text ? `/dashboard/invoices?${text}` : "/dashboard/invoices";
  };

  return (
    <div className="flex flex-col gap-4">
      {/* Only the first page without filters is live: that is where new invoices show up */}
      {!filtered && filters.page === 0 && <LiveRefresh />}
      {billing && (
        <div className="flex flex-wrap items-center gap-x-4 gap-y-1 rounded-lg border border-border bg-surface px-4 py-3 text-[13px]">
          {billing.unpaid > 0 ? (
            <>
              <span className="font-medium text-foreground">
                {t.invoices.summary.owed(
                  formatMoney(billing.unpaid_amount, locale),
                  billing.unpaid,
                )}
              </span>
              {billing.overdue > 0 && (
                <span className="text-critical">
                  {t.invoices.summary.overdue(
                    formatMoney(billing.overdue_amount, locale),
                  )}
                </span>
              )}
              {filters.collection !== "unpaid" && (
                <Link
                  href="/dashboard/invoices?collection=unpaid"
                  className="ml-auto text-muted underline-offset-4 hover:text-foreground hover:underline"
                >
                  {t.invoices.summary.seeUnpaid} →
                </Link>
              )}
            </>
          ) : (
            <span className="text-muted">{t.invoices.summary.none}</span>
          )}
        </div>
      )}
      <nav
        aria-label={t.invoices.collection.filterLabel}
        className="flex flex-wrap gap-1 border-b border-border"
      >
        {(["", "unpaid", "overdue", "paid"] as const).map((tab) => (
          <Link
            key={tab || "all"}
            href={tabLink(tab)}
            aria-current={filters.collection === tab ? "page" : undefined}
            className={cn(
              "-mb-px border-b-2 px-3 py-2 text-[13px] transition-colors",
              filters.collection === tab
                ? "border-foreground text-foreground"
                : "border-transparent text-muted hover:text-foreground",
            )}
          >
            {t.invoices.collection.filters[tab || "all"]}
          </Link>
        ))}
      </nav>
      <form
        method="get"
        className="grid gap-3 sm:grid-cols-2 lg:grid-cols-[minmax(0,1fr)_11rem_9.5rem_9.5rem_auto]"
      >
        {filters.collection && (
          <input type="hidden" name="collection" value={filters.collection} />
        )}
        <div className="relative">
          <Search
            className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-subtle"
            aria-hidden
          />
          <Input
            name="q"
            defaultValue={filters.q}
            placeholder={t.invoices.searchPlaceholder}
            aria-label={t.invoices.searchLabel}
            className="pl-9"
          />
        </div>
        <select
          name="status"
          defaultValue={filters.status}
          aria-label={t.invoices.statusLabel}
          className="h-9 rounded-md border border-border bg-background px-3 text-sm text-foreground"
        >
          <option value="">{t.invoices.allStatuses}</option>
          <option value="authorized">{t.invoices.statusAuthorized}</option>
          <option value="rejected">{t.invoices.statusRejected}</option>
          <option value="in_progress">{t.invoices.statusInProgress}</option>
        </select>
        <Input
          type="date"
          name="from"
          defaultValue={filters.from}
          aria-label={t.invoices.from}
          title={t.invoices.from}
        />
        <Input
          type="date"
          name="to"
          defaultValue={filters.to}
          aria-label={t.invoices.to}
          title={t.invoices.to}
        />
        <div className="flex gap-2">
          <button
            type="submit"
            className="inline-flex h-9 items-center rounded-md bg-foreground px-4 text-sm font-medium text-background hover:bg-foreground/90"
          >
            {t.invoices.search}
          </button>
          {filtered && (
            <Link
              href="/dashboard/invoices"
              className="inline-flex h-9 items-center rounded-md px-3 text-sm text-muted hover:text-foreground"
            >
              {t.invoices.clear}
            </Link>
          )}
        </div>
      </form>

      {profile &&
        !profile.legal_name &&
        result.invoices.some((invoice) => invoice.status === "authorized") && (
          <p className="rounded-md border border-border bg-surface px-4 py-3 text-[13px] text-muted">
            {t.invoices.profileMissing}{" "}
            <Link
              href="/dashboard/company#invoice-details"
              className="font-medium text-foreground underline-offset-4 hover:underline"
            >
              {t.invoices.profileMissingLink}
            </Link>
          </p>
        )}

      {result.invoices.length === 0 ? (
        <Card className="flex flex-col items-center gap-2 px-6 py-16 text-center">
          <FileText className="h-5 w-5 text-subtle" aria-hidden />
          <p className="text-sm font-medium">
            {filters.collection === "unpaid" || filters.collection === "overdue"
              ? t.invoices.collection.emptyUnpaid
              : filtered
                ? t.invoices.noResults
                : t.invoices.emptyTitle}
          </p>
          <p className="text-[13px] text-muted">
            {filters.collection === "unpaid" || filters.collection === "overdue"
              ? t.invoices.collection.emptyUnpaidHelp
              : filtered
                ? t.invoices.noResultsHelp
                : t.invoices.emptyHelp}
          </p>
          {!filtered ? (
            <div className="mt-3 flex flex-wrap justify-center gap-2">
              <Link href="/dashboard/invoices/new" className="inline-flex h-9 items-center gap-2 rounded-md bg-foreground px-4 text-sm font-medium text-background hover:bg-foreground/90">
                <Plus className="h-4 w-4" aria-hidden />
                {t.invoices.emptyActions.newInvoice}
              </Link>
              <Link href="/dashboard/integrations" className="inline-flex h-9 items-center rounded-md border border-border px-4 text-sm text-foreground hover:border-border-strong">
                {t.invoices.emptyActions.integrations}
              </Link>
            </div>
          ) : filters.collection === "unpaid" || filters.collection === "overdue" ? (
            <Link href="/dashboard/invoices/new" className="mt-3 inline-flex h-9 items-center gap-2 rounded-md border border-border px-4 text-sm text-foreground hover:border-border-strong">
              <Plus className="h-4 w-4" aria-hidden />
              {t.invoices.emptyActions.newInvoice}
            </Link>
          ) : null}
        </Card>
      ) : (
        <>
          <ul className="flex flex-col gap-3 md:hidden">
            {result.invoices.map((invoice) => (
              <MobileCard
                key={invoice.id}
                invoice={invoice}
                environment={environment}
                locale={locale}
                t={t}
                today={today}
              />
            ))}
          </ul>
          <Card className="hidden overflow-hidden md:block">
            <div className="table-scroll">
              <table className="w-full min-w-[1080px] text-left text-[13px]">
                <thead className="border-b border-border text-xs text-subtle">
                  <tr>
                    <th className="px-5 py-3 font-medium">
                      {t.invoices.columns.date}
                    </th>
                    <th className="px-5 py-3 font-medium">
                      {t.invoices.columns.voucher}
                    </th>
                    <th className="px-5 py-3 font-medium">
                      {t.invoices.columns.receiver}
                    </th>
                    <th className="px-5 py-3 text-right font-medium">
                      {t.invoices.columns.total}
                    </th>
                    <th className="px-5 py-3 font-medium">
                      {t.invoices.columns.collection}
                    </th>
                    <th className="px-5 py-3 font-medium">
                      {t.invoices.columns.status}
                    </th>
                    <th className="px-5 py-3 font-medium">
                      {t.invoices.columns.cae}
                    </th>
                    <th className="px-5 py-3 font-medium">
                      <span className="sr-only">{t.invoices.columns.pdf}</span>
                    </th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-border">
                  {result.invoices.map((invoice) => (
                    <RowTransition key={invoice.id}>
                      <Row
                        invoice={invoice}
                        environment={environment}
                        locale={locale}
                        t={t}
                        today={today}
                      />
                    </RowTransition>
                  ))}
                </tbody>
              </table>
            </div>
          </Card>
        </>
      )}

      {(filters.page > 0 || result.has_more) && (
        <nav
          className="flex items-center justify-between text-sm"
          aria-label={t.invoices.pages}
        >
          {filters.page > 0 ? (
            <Link
              href={pageLink(filters.page - 1)}
              className="text-muted hover:text-foreground"
            >
              ← {t.invoices.newer}
            </Link>
          ) : (
            <span />
          )}
          <span className="text-xs text-subtle">
            {t.invoices.page(filters.page + 1)}
          </span>
          {result.has_more ? (
            <Link
              href={pageLink(filters.page + 1)}
              className="text-muted hover:text-foreground"
            >
              {t.invoices.older} →
            </Link>
          ) : (
            <span />
          )}
        </nav>
      )}
    </div>
  );
}

function Row({
  invoice,
  environment,
  locale,
  t,
  today,
}: {
  invoice: InvoiceRow;
  environment: Environment;
  locale: Locale;
  t: Messages;
  today: string;
}) {
  const statuses: Record<string, string> = t.logs.statuses;
  const [kind, letter] = splitType(invoice.voucher_type);
  const number =
    invoice.number === null
      ? `${pad(invoice.point_of_sale, 4)}-…`
      : `${pad(invoice.point_of_sale, 4)}-${pad(invoice.number, 8)}`;
  return (
    <tr className="align-top transition-colors hover:bg-surface-raised/60">
      <td className="whitespace-nowrap px-5 py-3 tabular-nums text-muted">
        {formatDate(`${invoice.date}T12:00:00Z`, locale)}
        {/* The voucher date has no time: the time shown is when it was issued */}
        <p className="mt-0.5 text-xs text-subtle">
          {formatDateTime(invoice.created_at, locale)
            .split(", ")
            .pop()
            ?.slice(0, 5)}{" "}
          hs
        </p>
      </td>
      <td className="whitespace-nowrap px-5 py-3">
        <Link
          href={`/dashboard/invoices/${invoice.id}`}
          aria-label={t.invoices.open(
            `${t.invoices.kinds[kind]} ${letter} ${number}`,
          )}
          className="group"
        >
          <span className="text-foreground group-hover:underline group-hover:underline-offset-4">
            {t.invoices.kinds[kind]} {letter}
          </span>
          <span className="ml-2 font-mono text-muted group-hover:text-foreground">
            {number}
          </span>
        </Link>
      </td>
      <td className="whitespace-nowrap px-5 py-3 text-muted">
        {invoice.receiver_name && (
          <p
            className="max-w-[220px] truncate text-foreground"
            title={invoice.receiver_name}
          >
            {invoice.receiver_name}
          </p>
        )}
        {invoice.receiver_document_type === "final_consumer" ? (
          t.invoices.finalConsumer
        ) : (
          <>
            <span className="mr-1.5 text-xs uppercase text-subtle">
              {invoice.receiver_document_type}
            </span>
            <span className="font-mono">
              {invoice.receiver_document_type === "dni"
                ? invoice.receiver_document_number
                : formatCuit(invoice.receiver_document_number)}
            </span>
          </>
        )}
      </td>
      <td className="whitespace-nowrap px-5 py-3 text-right font-mono tabular-nums text-foreground">
        {money(invoice.total, invoice.currency, locale)}
        <NotesOnIt invoice={invoice} locale={locale} t={t} />
      </td>
      <td className="whitespace-nowrap px-5 py-3">
        {invoice.status === "authorized" &&
        kind === "invoice" &&
        !invoice.cancelled ? (
          <CollectionCell
            invoiceId={invoice.id}
            environment={environment}
            collection={invoice.collection}
            overdue={Boolean(
              invoice.collection?.due_date &&
              invoice.collection.due_date < today,
            )}
            dueLabel={
              invoice.collection?.due_date
                ? formatDate(`${invoice.collection.due_date}T12:00:00Z`, locale)
                : null
            }
            paidLabel={
              invoice.collection?.paid_at
                ? formatDate(invoice.collection.paid_at, locale)
                : null
            }
            hasEmail={Boolean(invoice.receiver_email)}
            voucher={`${t.invoices.kinds[kind]} ${letter} ${number}`}
          />
        ) : (
          <span className="text-subtle">—</span>
        )}
      </td>
      <td className="px-5 py-3">
        <Badge tone={TONES[invoice.status] ?? "neutral"}>
          {statuses[invoice.status] ?? invoice.status}
        </Badge>
        {invoice.cancelled && (
          <Badge tone="critical" className="ml-1.5">
            {t.invoices.note.cancelled}
          </Badge>
        )}
        {invoice.error && (
          <p className="mt-1 max-w-[260px] text-xs text-critical line-clamp-2">
            {invoice.error}
          </p>
        )}
      </td>
      <td className="whitespace-nowrap px-5 py-3">
        {invoice.cae ? (
          <>
            <span className="font-mono text-foreground">{invoice.cae}</span>
            {invoice.cae_due_date && (
              <p className="mt-0.5 text-xs text-subtle">
                {t.invoices.caeDue(
                  formatDate(`${invoice.cae_due_date}T12:00:00Z`, locale),
                )}
              </p>
            )}
          </>
        ) : (
          <span className="text-subtle">—</span>
        )}
      </td>
      <td className="whitespace-nowrap px-5 py-3 text-right">
        {invoice.status === "authorized" && (
          <div className="flex items-center justify-end gap-1.5">
            {kind === "invoice" && !invoice.cancelled && (
              <NoteButton
                invoiceId={invoice.id}
                environment={environment}
                voucher={`${t.invoices.kinds[kind]} ${letter} ${number}`}
                total={Number(invoice.owed)}
                totalLabel={money(invoice.owed, invoice.currency, locale)}
                customerEmail={invoice.receiver_email}
              />
            )}
            <EmailInvoiceButton
              invoiceId={invoice.id}
              environment={environment}
              voucher={`${t.invoices.kinds[kind]} ${letter} ${number}`}
              label={t.invoices.emailPdf(
                `${t.invoices.kinds[kind]} ${letter} ${number}`,
              )}
            />
            <a
              href={`/api/internal/documents/invoices/${invoice.id}/pdf?environment=${environment}`}
              target="_blank"
              rel="noopener"
              aria-label={t.invoices.downloadPdf(
                `${t.invoices.kinds[kind]} ${letter} ${number}`,
              )}
              className="inline-flex h-7 items-center gap-1.5 rounded-md border border-border px-2.5 text-xs text-muted transition-colors hover:border-border-strong hover:text-foreground"
            >
              <Download className="h-3.5 w-3.5" aria-hidden />
              PDF
            </a>
          </div>
        )}
      </td>
    </tr>
  );
}

/** Credit and debit notes on an invoice, and what is left of it. */
function NotesOnIt({
  invoice,
  locale,
  t,
}: {
  invoice: InvoiceRow;
  locale: Locale;
  t: Messages;
}) {
  const credited = Number(invoice.credited);
  const debited = Number(invoice.debited);
  if (credited === 0 && debited === 0) return null;
  return (
    <span className="mt-0.5 block text-xs font-normal text-subtle">
      {credited > 0 && (
        <span className="block">
          {t.invoices.credited(formatMoney(credited, locale, invoice.currency))}
        </span>
      )}
      {debited > 0 && (
        <span className="block">
          {t.invoices.debited(formatMoney(debited, locale, invoice.currency))}
        </span>
      )}
      {!invoice.cancelled && (
        <span className="block text-muted">
          {t.invoices.owedLeft(
            formatMoney(invoice.owed, locale, invoice.currency),
          )}
        </span>
      )}
    </span>
  );
}

/** Phones: one card per invoice instead of a wide table. */
function MobileCard({
  invoice,
  environment,
  locale,
  t,
  today,
}: {
  invoice: InvoiceRow;
  environment: Environment;
  locale: Locale;
  t: Messages;
  today: string;
}) {
  const statuses: Record<string, string> = t.logs.statuses;
  const [kind, letter] = splitType(invoice.voucher_type);
  const number =
    invoice.number === null
      ? `${pad(invoice.point_of_sale, 4)}-…`
      : `${pad(invoice.point_of_sale, 4)}-${pad(invoice.number, 8)}`;
  const voucher = `${t.invoices.kinds[kind]} ${letter} ${number}`;
  const authorized = invoice.status === "authorized";
  return (
    <li>
      <Card className="p-4">
        <Link
          href={`/dashboard/invoices/${invoice.id}`}
          className="flex items-start justify-between gap-3"
        >
          <span className="min-w-0">
            <span className="block truncate text-sm font-medium text-foreground">
              {invoice.receiver_name ??
                (invoice.receiver_document_type === "final_consumer"
                  ? t.invoices.finalConsumer
                  : invoice.receiver_document_type === "dni"
                    ? invoice.receiver_document_number
                    : formatCuit(invoice.receiver_document_number))}
            </span>
            <span className="mt-0.5 block text-xs text-muted">
              {t.invoices.kinds[kind]} {letter}{" "}
              <span className="font-mono">{number}</span>
            </span>
            <span className="block text-xs text-subtle">
              {formatDate(`${invoice.date}T12:00:00Z`, locale)}
            </span>
          </span>
          <span className="shrink-0 text-right">
            <span className="block font-mono text-sm font-semibold tabular-nums">
              {money(invoice.total, invoice.currency, locale)}
            </span>
            <NotesOnIt invoice={invoice} locale={locale} t={t} />
          </span>
        </Link>
        <div className="mt-3 flex flex-wrap items-center gap-1.5">
          <Badge tone={TONES[invoice.status] ?? "neutral"}>
            {statuses[invoice.status] ?? invoice.status}
          </Badge>
          {invoice.cancelled && (
            <Badge tone="critical">{t.invoices.note.cancelled}</Badge>
          )}
        </div>
        {invoice.error && (
          <p className="mt-2 text-xs text-critical line-clamp-3">
            {invoice.error}
          </p>
        )}
        {authorized && kind === "invoice" && !invoice.cancelled && (
          <div className="mt-3 border-t border-border pt-3">
            <CollectionCell
              invoiceId={invoice.id}
              environment={environment}
              collection={invoice.collection}
              overdue={Boolean(
                invoice.collection?.due_date &&
                invoice.collection.due_date < today,
              )}
              dueLabel={
                invoice.collection?.due_date
                  ? formatDate(
                      `${invoice.collection.due_date}T12:00:00Z`,
                      locale,
                    )
                  : null
              }
              paidLabel={
                invoice.collection?.paid_at
                  ? formatDate(invoice.collection.paid_at, locale)
                  : null
              }
              hasEmail={Boolean(invoice.receiver_email)}
              voucher={voucher}
            />
          </div>
        )}
        {authorized && (
          <div className="mt-3 flex items-center justify-end gap-1.5">
            {kind === "invoice" && !invoice.cancelled && (
              <NoteButton
                invoiceId={invoice.id}
                environment={environment}
                voucher={voucher}
                total={Number(invoice.owed)}
                totalLabel={money(invoice.owed, invoice.currency, locale)}
                customerEmail={invoice.receiver_email}
              />
            )}
            <EmailInvoiceButton
              invoiceId={invoice.id}
              environment={environment}
              voucher={voucher}
              label={t.invoices.emailPdf(voucher)}
            />
            <a
              href={`/api/internal/documents/invoices/${invoice.id}/pdf?environment=${environment}`}
              target="_blank"
              rel="noopener"
              aria-label={t.invoices.downloadPdf(voucher)}
              className="inline-flex h-7 items-center gap-1.5 rounded-md border border-border px-2.5 text-xs text-muted transition-colors hover:border-border-strong hover:text-foreground"
            >
              <Download className="h-3.5 w-3.5" aria-hidden />
              PDF
            </a>
          </div>
        )}
      </Card>
    </li>
  );
}

/** invoice_c → ["invoice", "C"]; credit_note_b → ["credit_note", "B"]. */
function splitType(
  type: string,
): ["invoice" | "credit_note" | "debit_note", string] {
  const letter = type.slice(-1).toUpperCase();
  const kind = type.slice(0, -2) as "invoice" | "credit_note" | "debit_note";
  return [kind, letter];
}

function pad(value: number, size: number) {
  return String(value).padStart(size, "0");
}

function money(amount: number | string, currency: string, locale: Locale) {
  return formatMoney(amount, locale, currency);
}
