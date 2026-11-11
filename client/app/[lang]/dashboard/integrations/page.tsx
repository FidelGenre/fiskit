import { Reveal } from "@/components/ui/reveal";
import type { Metadata } from "next";
import { getMessages } from "@/lib/i18n/server";
import { PageHeader } from "@/components/dashboard/page-header";
import { ErrorCard } from "@/components/dashboard/error-card";
import { MercadoPagoIntegration } from "@/components/dashboard/mercadopago-integration";
import { Skeleton } from "@/components/ui/skeleton";
import { backendJson, errorMessage } from "@/lib/backend";
import { currentEnvironment } from "@/lib/environment";
import type { AuthoritySettings, PaymentIntegration } from "@/lib/types";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: t.integrations.title };
}

export default async function IntegrationsPage() {
  const { t } = await getMessages();
  return (
    <>
      <PageHeader title={t.integrations.title} description={t.integrations.description} />
      <Reveal fallback={<Skeleton className="h-48" />}>
        <MercadoPago />
      </Reveal>
    </>
  );
}

async function MercadoPago() {
  const [environment, { t }] = await Promise.all([currentEnvironment(), getMessages()]);
  let integration: PaymentIntegration;
  let settings: AuthoritySettings;
  try {
    [integration, settings] = await Promise.all([
      backendJson<PaymentIntegration>("integrations/mercadopago"),
      backendJson<AuthoritySettings>("authority/settings"),
    ]);
  } catch (e) {
    return <ErrorCard message={errorMessage(e, t)} />;
  }
  const invoicesEnvironment = integration.environment ?? environment;
  return (
    <MercadoPagoIntegration
      initial={integration}
      environment={environment}
      hasPointOfSale={settings.default_point_of_sale[invoicesEnvironment] !== null}
    />
  );
}
