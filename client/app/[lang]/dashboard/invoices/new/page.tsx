import type { Metadata } from "next";
import Link from "next/link";
import { ArrowLeft } from "lucide-react";
import { getMessages } from "@/lib/i18n/server";
import { PageHeader } from "@/components/dashboard/page-header";
import {
  NewInvoiceForm,
  type InvoiceCopy,
} from "@/components/dashboard/new-invoice-form";
import { Reveal } from "@/components/ui/reveal";
import { Skeleton } from "@/components/ui/skeleton";
import { backendJson } from "@/lib/backend";
import { currentEnvironment } from "@/lib/environment";
import type { Customer, InvoiceDetail, IssuerProfile } from "@/lib/types";
import type { Messages } from "@/lib/i18n/messages";

type Params = Record<string, string | string[] | undefined>;

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: t.invoices.newInvoice.title };
}

export default async function NewInvoicePage({
  searchParams,
}: {
  searchParams: Promise<Params>;
}) {
  const { t } = await getMessages();
  const m = t.invoices.newInvoice;
  return (
    <div className="mx-auto max-w-3xl">
      <Link
        href="/dashboard/invoices"
        className="mb-4 inline-flex items-center gap-1.5 text-[13px] text-muted hover:text-foreground"
      >
        <ArrowLeft className="h-3.5 w-3.5" aria-hidden />
        {m.back}
      </Link>
      <PageHeader title={m.title} description={m.description} />
      <Reveal fallback={<Skeleton className="h-[900px]" />}>
        <Form searchParams={searchParams} />
      </Reveal>
    </div>
  );
}

/** Reads the environment cookie and the company's VAT condition, so it streams in after the shell. */
async function Form({ searchParams }: { searchParams: Promise<Params> }) {
  const [environment, profile, raw, { t }] = await Promise.all([
    currentEnvironment(),
    backendJson<IssuerProfile>("documents/issuer-profile").catch(() => null),
    searchParams,
    getMessages(),
  ]);
  // "Repeat" or "Fix and retry": ?from=<invoice id> starts from that invoice
  const from = Array.isArray(raw.from) ? raw.from[0] : raw.from;
  const source =
    from && /^[0-9a-f-]{36}$/.test(from)
      ? await backendJson<InvoiceDetail>(
          `dashboard/invoices/${from}?environment=${environment}`,
        ).catch(() => null)
      : null;
  const copied =
    source && source.invoice.voucher_type.startsWith("invoice_")
      ? copyOf(source, t)
      : null;
  // From the contacts book: ?customer=cuit-30712345671 starts with that customer loaded
  const wanted = (
    Array.isArray(raw.customer) ? raw.customer[0] : raw.customer
  )?.match(/^(cuit|cuil|dni)-(\d{7,11})$/);
  const initialCustomer = copied
    ? copied.customer
    : wanted
      ? ((
          await backendJson<Customer[]>(
            `dashboard/customers?environment=${environment}&q=${wanted[2]}&limit=5`,
          ).catch(() => [])
        ).find(
          (customer) =>
            customer.document_type === wanted[1] &&
            customer.document_number === wanted[2],
        ) ?? null)
      : null;
  const condition = profile?.vat_condition;
  // Today in Argentina, computed here so the form renders the same on the server and in the browser
  const today = new Intl.DateTimeFormat("en-CA", {
    timeZone: "America/Argentina/Buenos_Aires",
  }).format(new Date());
  return (
    <NewInvoiceForm
      environment={environment}
      issuer={
        condition === "monotributo" ||
        condition === "registered" ||
        condition === "exempt"
          ? condition
          : null
      }
      today={today}
      activityStart={profile?.activity_start ?? null}
      initialCustomer={initialCustomer}
      copy={copied?.copy ?? null}
    />
  );
}

/** What "Repeat" copies from an invoice: its customer, lines, VAT rate, concept, notes and payment follow-up. */
function copyOf(
  detail: InvoiceDetail,
  t: Messages,
): { customer: Customer | null; copy: InvoiceCopy } {
  const row = detail.invoice;
  const letter = row.voucher_type.slice(-1).toUpperCase();
  const voucher = `${t.invoices.kinds.invoice} ${letter} ${String(row.point_of_sale).padStart(4, "0")}-${row.number === null ? "…" : String(row.number).padStart(8, "0")}`;
  const identified = row.receiver_document_type !== "final_consumer";
  return {
    customer: identified
      ? {
          document_type:
            row.receiver_document_type === "dni"
              ? "dni"
              : row.receiver_document_type === "cuil"
                ? "cuil"
                : "cuit",
          document_number: row.receiver_document_number,
          vat_condition_id: detail.receiver_vat_condition_id,
          name: row.receiver_name,
          email: row.receiver_email,
          address: detail.receiver_address,
          invoices: 0,
          invoiced: 0,
          unpaid: 0,
          unpaid_amount: 0,
          last_invoice_at: row.created_at,
        }
      : null,
    copy: {
      voucher,
      type: row.voucher_type as InvoiceCopy["type"],
      finalConsumer: !identified,
      concept: detail.concept === "products" ? "products" : "services",
      // Invoices made through the API may have no lines: then one line with the total
      lines: detail.items.length
        ? detail.items.map((item) => ({
            description: item.description,
            quantity: String(Number(item.quantity)),
            price: String(Number(item.unit_price)),
          }))
        : [
            {
              description: "",
              quantity: "1",
              price: String(Number(row.total)),
            },
          ],
      rate: detail.vat_breakdown[0]?.rate ?? null,
      notes: detail.notes,
      collect: Boolean(row.collection),
    },
  };
}
