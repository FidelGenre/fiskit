import type { Metadata } from "next";
import Link from "next/link";
import { FilePlus2, Plus, Search, Users } from "lucide-react";
import { getMessages } from "@/lib/i18n/server";
import { PageHeader } from "@/components/dashboard/page-header";
import { ErrorCard } from "@/components/dashboard/error-card";
import { CustomerEditButton } from "@/components/dashboard/customer-edit-button";
import { Badge } from "@/components/ui/badge";
import { Card } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Reveal } from "@/components/ui/reveal";
import { Skeleton, TableSkeleton } from "@/components/ui/skeleton";
import { backendJson, errorMessage } from "@/lib/backend";
import { currentEnvironment } from "@/lib/environment";
import type { Customer } from "@/lib/types";
import type { Locale } from "@/lib/i18n/locales";
import { formatCuit, formatDate, formatMoney } from "@/lib/utils";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: t.customers.title };
}

type Params = Record<string, string | string[] | undefined>;

export default async function CustomersPage({
  searchParams,
}: {
  searchParams: Promise<Params>;
}) {
  const { t } = await getMessages();
  return (
    <>
      <PageHeader
        title={t.customers.title}
        description={t.customers.description}
        action={
          <Link
            href="/dashboard/invoices/new"
            className="inline-flex h-9 items-center gap-2 rounded-md bg-foreground px-4 text-sm font-medium text-background hover:bg-foreground/90"
          >
            <Plus className="h-4 w-4" aria-hidden />
            {t.customers.newInvoice}
          </Link>
        }
      />
      <Reveal
        fallback={
          <>
            <Skeleton className="mb-4 h-9" />
            <TableSkeleton columns={6} />
          </>
        }
      >
        <List searchParams={searchParams} />
      </Reveal>
    </>
  );
}

async function List({ searchParams }: { searchParams: Promise<Params> }) {
  const [{ t, locale }, environment, raw] = await Promise.all([
    getMessages(),
    currentEnvironment(),
    searchParams,
  ]);
  const q = (Array.isArray(raw.q) ? raw.q[0] : raw.q)?.trim() ?? "";
  const query = new URLSearchParams({ environment, limit: "200" });
  if (q) query.set("q", q);
  let customers: Customer[];
  try {
    customers = await backendJson<Customer[]>(`dashboard/customers?${query}`);
  } catch (e) {
    return <ErrorCard message={errorMessage(e, t)} />;
  }
  const c = t.customers;

  return (
    <div className="flex flex-col gap-4">
      <form method="get" className="flex gap-2 sm:max-w-md">
        <div className="relative flex-1">
          <Search
            className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-subtle"
            aria-hidden
          />
          <Input
            name="q"
            defaultValue={q}
            placeholder={c.searchPlaceholder}
            aria-label={c.searchLabel}
            className="pl-9"
          />
        </div>
        <button
          type="submit"
          className="inline-flex h-9 items-center rounded-md bg-foreground px-4 text-sm font-medium text-background hover:bg-foreground/90"
        >
          {c.search}
        </button>
        {q && (
          <Link
            href="/dashboard/customers"
            className="inline-flex h-9 items-center px-2 text-sm text-muted hover:text-foreground"
          >
            {c.clear}
          </Link>
        )}
      </form>

      {customers.length === 0 ? (
        <Card className="flex flex-col items-center gap-2 px-6 py-16 text-center">
          <Users className="h-5 w-5 text-subtle" aria-hidden />
          <p className="text-sm font-medium">
            {q ? c.noResults : c.emptyTitle}
          </p>
          {!q && (
            <p className="max-w-md text-[13px] text-muted">{c.emptyHelp}</p>
          )}
          {!q && (
            <Link href="/dashboard/invoices/new" className="mt-3 inline-flex h-9 items-center gap-2 rounded-md bg-foreground px-4 text-sm font-medium text-background hover:bg-foreground/90">
              <Plus className="h-4 w-4" aria-hidden />
              {c.emptyAction}
            </Link>
          )}
        </Card>
      ) : (
        <Card className="overflow-hidden">
          <div className="table-scroll">
            <table className="w-full min-w-[960px] text-left text-[13px]">
              <thead className="border-b border-border text-xs text-subtle">
                <tr>
                  <th className="px-5 py-3 font-medium">{c.columns.name}</th>
                  <th className="px-5 py-3 text-right font-medium">
                    {c.columns.invoices}
                  </th>
                  <th className="px-5 py-3 text-right font-medium">
                    {c.columns.invoiced}
                  </th>
                  <th className="px-5 py-3 font-medium">{c.columns.unpaid}</th>
                  <th className="px-5 py-3 font-medium">{c.columns.last}</th>
                  <th className="px-5 py-3">
                    <span className="sr-only">{c.invoiceThem}</span>
                  </th>
                </tr>
              </thead>
              <tbody className="divide-y divide-border">
                {customers.map((customer) => (
                  <tr
                    key={`${customer.document_type}-${customer.document_number}`}
                    className="align-top hover:bg-surface-raised/60"
                  >
                    <td className="px-5 py-3">
                      <p className="font-medium text-foreground">
                        {customer.name ?? c.noName}
                      </p>
                      <p className="mt-0.5 text-xs text-muted">
                        <span className="mr-1.5 uppercase text-subtle">
                          {customer.document_type}
                        </span>
                        <span className="font-mono">
                          {customer.document_type === "dni"
                            ? customer.document_number
                            : formatCuit(customer.document_number)}
                        </span>
                        {customer.email && (
                          <span className="ml-2">{customer.email}</span>
                        )}
                      </p>
                    </td>
                    <td className="whitespace-nowrap px-5 py-3 text-right tabular-nums text-muted">
                      {customer.invoices}
                    </td>
                    <td className="whitespace-nowrap px-5 py-3 text-right font-mono tabular-nums">
                      {money(customer.invoiced, locale)}
                    </td>
                    <td className="whitespace-nowrap px-5 py-3">
                      {customer.unpaid > 0 ? (
                        <Link
                          href={`/dashboard/invoices?collection=unpaid&q=${customer.document_number}`}
                          className="group inline-flex flex-col"
                        >
                          <span className="font-mono tabular-nums text-foreground group-hover:underline">
                            {money(customer.unpaid_amount, locale)}
                          </span>
                          <span className="text-xs text-subtle">
                            {c.unpaidCount(customer.unpaid)}
                          </span>
                        </Link>
                      ) : (
                        <Badge tone="good">{c.upToDate}</Badge>
                      )}
                    </td>
                    <td className="whitespace-nowrap px-5 py-3 text-muted">
                      {formatDate(customer.last_invoice_at, locale)}
                    </td>
                    <td className="whitespace-nowrap px-5 py-3 text-right">
                      <div className="flex items-center justify-end gap-1.5">
                        <Link
                          href={`/dashboard/invoices?q=${customer.document_number}`}
                          className="inline-flex h-7 items-center rounded-md px-2 text-xs text-muted hover:text-foreground"
                        >
                          {c.seeInvoices}
                        </Link>
                        <CustomerEditButton
                          customer={customer}
                          environment={environment}
                        />
                        <Link
                          href={`/dashboard/invoices/new?customer=${customer.document_type}-${customer.document_number}`}
                          className="inline-flex h-7 items-center gap-1.5 rounded-md border border-border px-2.5 text-xs text-muted transition-colors hover:border-border-strong hover:text-foreground"
                        >
                          <FilePlus2 className="h-3.5 w-3.5" aria-hidden />
                          {c.invoiceThem}
                        </Link>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </Card>
      )}
    </div>
  );
}

function money(amount: number | string, locale: Locale) {
  return formatMoney(amount, locale);
}
