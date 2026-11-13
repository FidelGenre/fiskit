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
import type { IssuerProfile } from "@/lib/types";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: t.invoices.newInvoice.title };
}

export default async function NewInvoicePage() {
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
        <Form />
      </Reveal>
    </div>
  );
}

/** Reads the environment cookie and the company's VAT condition, so it streams in after the shell. */
async function Form() {
  const [environment, profile] = await Promise.all([
    currentEnvironment(),
    backendJson<IssuerProfile>("documents/issuer-profile").catch(() => null),
  ]);
  const condition = profile?.vat_condition;
  // Today in Argentina, computed here so the form renders the same on the server and in the browser
  const today = new Intl.DateTimeFormat("en-CA", { timeZone: "America/Argentina/Buenos_Aires" }).format(new Date());
  return (
    <NewInvoiceForm
      environment={environment}
      issuer={condition === "monotributo" || condition === "registered" || condition === "exempt" ? condition : null}
      today={today}
    />
  );
}
