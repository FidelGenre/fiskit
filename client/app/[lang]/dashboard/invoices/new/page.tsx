import type { Metadata } from "next";
import Link from "next/link";
import { ArrowLeft } from "lucide-react";
import { getMessages } from "@/lib/i18n/server";
import { PageHeader } from "@/components/dashboard/page-header";
import { NewInvoiceForm } from "@/components/dashboard/new-invoice-form";
import { Reveal } from "@/components/ui/reveal";
import { Skeleton } from "@/components/ui/skeleton";
import { backendJson } from "@/lib/backend";
import { currentEnvironment } from "@/lib/environment";
import type { Customer, IssuerProfile } from "@/lib/types";

type Params = Record<string, string | string[] | undefined>;

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: t.invoices.newInvoice.title };
}

export default async function NewInvoicePage({ searchParams }: { searchParams: Promise<Params> }) {
  const { t } = await getMessages();
  const m = t.invoices.newInvoice;
  return (
    <div className="mx-auto max-w-3xl">
      <Link href="/dashboard/invoices" className="mb-4 inline-flex items-center gap-1.5 text-[13px] text-muted hover:text-foreground">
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
  const [environment, profile, raw] = await Promise.all([
    currentEnvironment(),
    backendJson<IssuerProfile>("documents/issuer-profile").catch(() => null),
    searchParams,
  ]);
  // From the contacts book: ?customer=cuit-30712345671 starts with that customer loaded
  const wanted = (Array.isArray(raw.customer) ? raw.customer[0] : raw.customer)?.match(/^(cuit|cuil|dni)-(\d{7,11})$/);
  const initialCustomer = wanted
    ? ((await backendJson<Customer[]>(`dashboard/customers?environment=${environment}&q=${wanted[2]}&limit=5`).catch(() => [])).find(
        (customer) => customer.document_type === wanted[1] && customer.document_number === wanted[2],
      ) ?? null)
    : null;
  const condition = profile?.vat_condition;
  // Today in Argentina, computed here so the form renders the same on the server and in the browser
  const today = new Intl.DateTimeFormat("en-CA", { timeZone: "America/Argentina/Buenos_Aires" }).format(new Date());
  return (
    <NewInvoiceForm
      environment={environment}
      issuer={condition === "monotributo" || condition === "registered" || condition === "exempt" ? condition : null}
      today={today}
      activityStart={profile?.activity_start ?? null}
      initialCustomer={initialCustomer}
    />
  );
}
