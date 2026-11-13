import { Reveal } from "@/components/ui/reveal";
import type { Metadata } from "next";
import { getMessages } from "@/lib/i18n/server";
import { PageHeader } from "@/components/dashboard/page-header";
import { BillingManager } from "@/components/dashboard/billing-manager";
import { ErrorCard } from "@/components/dashboard/error-card";
import { Skeleton } from "@/components/ui/skeleton";
import { backendJson, errorMessage } from "@/lib/backend";
import { currentAccount } from "@/lib/auth";
import type { BillingOverview } from "@/lib/types";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: t.billing.title };
}

export default async function BillingPage() {
  const { t } = await getMessages();
  return (
    <>
      <PageHeader title={t.billing.title} description={t.billing.description} />
      <Reveal fallback={<Skeleton className="h-72" />}>
        <Billing />
      </Reveal>
    </>
  );
}

async function Billing() {
  const { t } = await getMessages();
  let overview: BillingOverview;
  try {
    overview = await backendJson<BillingOverview>("billing");
  } catch (e) {
    return <ErrorCard message={errorMessage(e, t)} />;
  }
  const account = await currentAccount();
  return <BillingManager initial={overview} accountEmail={account?.email ?? ""} />;
}
