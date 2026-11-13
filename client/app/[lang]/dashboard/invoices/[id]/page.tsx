import type { Metadata } from "next";
import Link from "next/link";
import { ArrowLeft, Copy, Download, RotateCcw } from "lucide-react";
import { getMessages } from "@/lib/i18n/server";
import { CollectionCell } from "@/components/dashboard/collection-cell";
import { EmailInvoiceButton } from "@/components/dashboard/email-invoice-button";
import { ErrorCard } from "@/components/dashboard/error-card";
import { NoteButton } from "@/components/dashboard/note-button";
import { Badge } from "@/components/ui/badge";
import { Card } from "@/components/ui/card";
import { Reveal } from "@/components/ui/reveal";
import { Skeleton } from "@/components/ui/skeleton";
import { BackendError, backendJson, errorMessage } from "@/lib/backend";
import { currentEnvironment } from "@/lib/environment";
import type { InvoiceDetail, InvoiceRow } from "@/lib/types";
import type { Locale } from "@/lib/i18n/locales";
import type { Messages } from "@/lib/i18n/messages";
import { formatCuit, formatDate, formatDateTime, formatMoney } from "@/lib/utils";

/** One invoice of the session's company: nothing to prerender, it renders on request. */
export const instant = false;

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: t.invoices.title };
}

const TONES: Record<string, "neutral" | "good" | "warning" | "critical" | "accent"> = {
  pending: "neutral",
  processing: "accent",
  authorized: "good",
  rejected: "critical",
  reconciling: "warning",
  failed: "critical",
};

export default async function InvoiceDetailPage({ params }: { params: Promise<{ id: string }> }) {
  const { t } = await getMessages();
  return (
    <div className="mx-auto max-w-5xl">
      <Link href="/dashboard/invoices" className="mb-4 inline-flex items-center gap-1.5 text-[13px] text-muted hover:text-foreground">
        <ArrowLeft className="h-3.5 w-3.5" aria-hidden />
        {t.invoices.detail.back}
      </Link>
      <Reveal fallback={<Skeleton className="h-[640px]" />}>
        <Detail params={params} />
      </Reveal>
    </div>
  );
}

/** "Factura C 0001-00000042" and its parts. */
function voucherOf(row: InvoiceRow, t: Messages) {
  const letter = row.voucher_type.slice(-1).toUpperCase();
  const kind = row.voucher_type.slice(0, -2) as "invoice" | "credit_note" | "debit_note";
  const number = `${String(row.point_of_sale).padStart(4, "0")}-${row.number === null ? "…" : String(row.number).padStart(8, "0")}`;
  return { kind, letter, number, title: `${t.invoices.kinds[kind]} ${letter} ${number}` };
}

async function Detail({ params }: { params: Promise<{ id: string }> }) {
  const [{ id }, environment, { t, locale }] = await Promise.all([params, currentEnvironment(), getMessages()]);
  const d = t.invoices.detail;
  if (!/^[0-9a-f-]{36}$/.test(id)) return <ErrorCard message={d.notFound} />;
  let detail: InvoiceDetail;
  try {
    detail = await backendJson<InvoiceDetail>(`dashboard/invoices/${id}?environment=${environment}`);
  } catch (e) {
    return <ErrorCard message={e instanceof BackendError && /404/.test(e.message) ? d.notFound : errorMessage(e, t)} />;
  }
  const row = detail.invoice;
  const voucher = voucherOf(row, t);
  const statuses: Record<string, string> = t.logs.statuses;
  const isInvoice = voucher.kind === "invoice";
  const authorized = row.status === "authorized";
  const today = new Intl.DateTimeFormat("en-CA", { timeZone: "America/Argentina/Buenos_Aires" }).format(new Date());
  const money = (value: number) => formatMoney(value, locale, row.currency);
  const action =
    "inline-flex h-9 items-center gap-2 rounded-md border border-border px-3.5 text-sm text-foreground transition-colors hover:border-border-strong";

  return (
    <div className="flex flex-col gap-6">
      {/* Title and what can be done with it */}
      <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
        <div className="min-w-0">
          <h1 className="text-2xl font-semibold tracking-tight">
            {t.invoices.kinds[voucher.kind]} {voucher.letter} <span className="font-mono text-xl text-muted">{voucher.number}</span>
          </h1>
          <div className="mt-2 flex flex-wrap items-center gap-2">
            <Badge tone={TONES[row.status] ?? "neutral"}>{statuses[row.status] ?? row.status}</Badge>
            {row.cancelled && <Badge tone="critical">{t.invoices.note.cancelled}</Badge>}
            <span className="font-mono text-lg font-semibold tabular-nums">{money(row.total)}</span>
          </div>
          {row.error && <p className="mt-2 max-w-xl text-[13px] text-critical">{row.error}</p>}
        </div>
        <div className="flex flex-wrap items-center gap-2">
          {isInvoice && (
            <Link href={`/dashboard/invoices/new?from=${row.id}`} className={action} title={d.repeatHelp}>
              {authorized ? <Copy className="h-4 w-4" aria-hidden /> : <RotateCcw className="h-4 w-4" aria-hidden />}
              {authorized ? d.repeat : d.retry}
            </Link>
          )}
          {authorized && (
            <>
              {isInvoice && !row.cancelled && (
                <NoteButton
                  invoiceId={row.id}
                  environment={environment}
                  voucher={voucher.title}
                  total={Number(row.owed)}
                  totalLabel={money(row.owed)}
                  customerEmail={row.receiver_email}
                />
              )}
              <EmailInvoiceButton invoiceId={row.id} environment={environment} voucher={voucher.title} label={t.invoices.emailPdf(voucher.title)} />
              <a href={`/api/internal/documents/invoices/${row.id}/pdf?environment=${environment}`} target="_blank" rel="noopener" className={action}>
                <Download className="h-4 w-4" aria-hidden />
                PDF
              </a>
            </>
          )}
        </div>
      </div>

      <div className="grid gap-4 lg:grid-cols-3">
        <div className="flex flex-col gap-4 lg:col-span-2">
          {/* Customer */}
          <Card className="p-5">
            <p className="text-[13px] font-medium text-muted">{d.customer}</p>
            <p className="mt-2 text-base font-medium">
              {row.receiver_name ?? (row.receiver_document_type === "final_consumer" ? t.invoices.finalConsumer : "—")}
            </p>
            <dl className="mt-3 grid gap-x-6 gap-y-2 text-[13px] sm:grid-cols-2">
              {row.receiver_document_type !== "final_consumer" && (
                <Field label={d.document}>
                  <span className="mr-1.5 uppercase text-subtle">{row.receiver_document_type}</span>
                  <span className="font-mono">
                    {row.receiver_document_type === "dni" ? row.receiver_document_number : formatCuit(row.receiver_document_number)}
                  </span>
                </Field>
              )}
              {detail.receiver_vat_condition_id > 0 && (
                <Field label={d.vatCondition}>
                  {(t.invoices.newInvoice.vatConditions as Record<string, string>)[String(detail.receiver_vat_condition_id)] ?? detail.receiver_vat_condition_id}
                </Field>
              )}
              {row.receiver_email && <Field label={d.email}>{row.receiver_email}</Field>}
              {detail.receiver_address && <Field label={d.address}>{detail.receiver_address}</Field>}
            </dl>
          </Card>

          {/* Lines and amounts */}
          <Card className="overflow-hidden">
            <p className="border-b border-border px-5 py-3 text-[13px] font-medium text-muted">{d.items}</p>
            {detail.items.length > 0 && (
              <div className="table-scroll">
                <table className="w-full min-w-[480px] text-left text-[13px]">
                  <thead className="text-xs text-subtle">
                    <tr>
                      <th className="px-5 py-2 font-medium">{t.invoices.newInvoice.lineDescription}</th>
                      <th className="px-3 py-2 text-right font-medium">{d.quantity}</th>
                      <th className="px-3 py-2 text-right font-medium">{d.unitPrice}</th>
                      <th className="px-5 py-2 text-right font-medium">{d.subtotal}</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-border">
                    {detail.items.map((item, index) => (
                      <tr key={index}>
                        <td className="px-5 py-2.5">{item.description}</td>
                        <td className="px-3 py-2.5 text-right tabular-nums text-muted">{Number(item.quantity)}</td>
                        <td className="px-3 py-2.5 text-right font-mono tabular-nums text-muted">{money(item.unit_price)}</td>
                        <td className="px-5 py-2.5 text-right font-mono tabular-nums">{money(Number(item.quantity) * Number(item.unit_price))}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
            {detail.amounts && (
              <dl className="ml-auto grid w-full max-w-xs grid-cols-[1fr_auto] gap-x-6 gap-y-1 px-5 py-4 text-[13px]">
                {detail.vat_breakdown.length > 0 && (
                  <>
                    <dt className="text-muted">{d.net}</dt>
                    <dd className="text-right font-mono tabular-nums">{money(detail.amounts.net)}</dd>
                    {detail.vat_breakdown.map((vat) => (
                      <Pair key={vat.rate} label={d.vat(vat.rate.replace(".", locale === "es" ? "," : "."))} value={money(vat.amount)} />
                    ))}
                  </>
                )}
                {Number(detail.amounts.untaxed) > 0 && <Pair label={d.untaxed} value={money(detail.amounts.untaxed)} />}
                {Number(detail.amounts.exempt) > 0 && <Pair label={d.exempt} value={money(detail.amounts.exempt)} />}
                <dt className="font-medium">{d.total}</dt>
                <dd className="text-right font-mono text-base font-semibold tabular-nums">{money(detail.amounts.total)}</dd>
              </dl>
            )}
            {detail.notes && (
              <p className="border-t border-border px-5 py-3 text-[13px] text-muted">
                <span className="font-medium text-foreground">{d.notes}:</span> {detail.notes}
              </p>
            )}
          </Card>

          {/* The invoice a note modifies, or the notes on an invoice */}
          {detail.original && (
            <Card className="p-5">
              <p className="text-[13px] font-medium text-muted">{d.original}</p>
              <VoucherLink row={detail.original} t={t} locale={locale} />
            </Card>
          )}
          {isInvoice && authorized && (
            <Card className="p-5">
              <p className="text-[13px] font-medium text-muted">{d.notesOnIt}</p>
              {detail.notes_on_it.length === 0 ? (
                <p className="mt-2 text-[13px] text-subtle">{d.noNotes}</p>
              ) : (
                <>
                  <ul className="mt-2 divide-y divide-border">
                    {detail.notes_on_it.map((note) => (
                      <li key={note.id}>
                        <VoucherLink row={note} t={t} locale={locale} signed />
                      </li>
                    ))}
                  </ul>
                  <p className="mt-3 flex justify-between border-t border-border pt-3 text-[13px]">
                    <span className="font-medium">{d.owed}</span>
                    <span className="font-mono font-semibold tabular-nums">{money(row.owed)}</span>
                  </p>
                </>
              )}
            </Card>
          )}
        </div>

        <div className="flex flex-col gap-4">
          {/* Tax data */}
          <Card className="p-5">
            <dl className="grid gap-3 text-[13px]">
              <Field label={d.date}>{formatDate(`${row.date}T12:00:00Z`, locale)}</Field>
              {row.cae && <Field label="CAE"><span className="font-mono">{row.cae}</span></Field>}
              {row.cae_due_date && <Field label={d.caeDue}>{formatDate(`${row.cae_due_date}T12:00:00Z`, locale)}</Field>}
              {detail.concept && <Field label={d.concept}>{d.concepts[detail.concept]}</Field>}
              {detail.service_period && (
                <>
                  <Field label={d.period}>
                    {formatDate(`${detail.service_period.from}T12:00:00Z`, locale)} – {formatDate(`${detail.service_period.to}T12:00:00Z`, locale)}
                  </Field>
                  <Field label={d.paymentDue}>{formatDate(`${detail.service_period.payment_due_date}T12:00:00Z`, locale)}</Field>
                </>
              )}
            </dl>
          </Card>

          {isInvoice && authorized && !row.cancelled && (
            <Card className="p-5">
              <p className="mb-3 text-[13px] font-medium text-muted">{d.collection}</p>
              <CollectionCell
                invoiceId={row.id}
                environment={environment}
                collection={row.collection}
                overdue={Boolean(row.collection?.due_date && row.collection.due_date < today)}
                dueLabel={row.collection?.due_date ? formatDate(`${row.collection.due_date}T12:00:00Z`, locale) : null}
                paidLabel={row.collection?.paid_at ? formatDate(row.collection.paid_at, locale) : null}
                hasEmail={Boolean(row.receiver_email)}
                voucher={voucher.title}
              />
            </Card>
          )}

          {/* History */}
          <Card className="p-5">
            <p className="text-[13px] font-medium text-muted">{d.history}</p>
            <ol className="mt-3 flex flex-col gap-3 border-l border-border pl-4 text-[13px]">
              {detail.events.map((event) => (
                <li key={event.id} className="relative">
                  <span className="absolute -left-[21px] top-1.5 h-2 w-2 rounded-full bg-border-strong" aria-hidden />
                  <p className="text-foreground">
                    {event.event_type === "CREATED"
                      ? d.events.CREATED
                      : event.event_type === "EMAIL_QUEUED"
                        ? d.events.EMAIL_QUEUED(event.message ?? "")
                        : event.event_type === "AUTHORITY_ERROR"
                          ? `${d.events.AUTHORITY_ERROR}${event.error_code ? ` ${event.error_code}` : ""}`
                          : event.event_type === "STATUS_CHANGED"
                            ? d.events.status(statuses[event.previous_status ?? ""] ?? "—", statuses[event.new_status ?? ""] ?? "—")
                            : event.event_type}
                  </p>
                  {event.event_type === "AUTHORITY_ERROR" && event.message && <p className="text-xs text-critical">{event.message}</p>}
                  <p className="text-xs text-subtle">{formatDateTime(event.occurred_at, locale)}</p>
                </li>
              ))}
            </ol>
          </Card>
        </div>
      </div>
    </div>
  );
}

function Field({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <div>
      <dt className="text-xs text-subtle">{label}</dt>
      <dd className="mt-0.5 text-foreground">{children}</dd>
    </div>
  );
}

function Pair({ label, value }: { label: string; value: string }) {
  return (
    <>
      <dt className="text-muted">{label}</dt>
      <dd className="text-right font-mono tabular-nums">{value}</dd>
    </>
  );
}

/** A related voucher, opening its own detail; credit notes show as a negative amount. */
function VoucherLink({ row, t, locale, signed }: { row: InvoiceRow; t: Messages; locale: Locale; signed?: boolean }) {
  const voucher = voucherOf(row, t);
  const statuses: Record<string, string> = t.logs.statuses;
  const sign = signed ? (voucher.kind === "credit_note" ? "−" : "+") : "";
  return (
    <Link href={`/dashboard/invoices/${row.id}`} className="flex items-center justify-between gap-3 py-2 text-[13px] hover:text-foreground">
      <span className="min-w-0">
        <span className="text-foreground underline-offset-4 hover:underline">{voucher.title}</span>
        <span className="ml-2 text-xs text-subtle">{formatDate(`${row.date}T12:00:00Z`, locale)}</span>
        {row.status !== "authorized" && <span className="ml-2 text-xs text-critical">{statuses[row.status] ?? row.status}</span>}
      </span>
      <span className="font-mono tabular-nums">
        {sign}
        {formatMoney(row.total, locale, row.currency)}
      </span>
    </Link>
  );
}
