import { Reveal } from "@/components/ui/reveal";
import type { Metadata } from "next";
import { getMessages } from "@/lib/i18n/server";
import { PageHeader } from "@/components/dashboard/page-header";
import { KeysManager } from "@/components/dashboard/keys-manager";
import { WebhooksManager } from "@/components/dashboard/webhooks-manager";
import { ApiActivity } from "@/components/dashboard/api-activity";
import { currentEnvironment } from "@/lib/environment";
import { ErrorCard } from "@/components/dashboard/error-card";
import { Skeleton } from "@/components/ui/skeleton";
import { backendJson, errorMessage } from "@/lib/backend";
import type { ApiKey, WebhookSettings } from "@/lib/types";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: t.keys.title };
}

export default async function KeysPage() {
  const { t } = await getMessages();
  return (
    <>
      <PageHeader
        title={t.keys.title}
        description={t.keys.description}
      />
      <Reveal
        fallback={
          <div className="flex flex-col gap-6">
            <Skeleton className="h-48" />
            <Skeleton className="h-48" />
          </div>
        }
      >
        <Keys />
      </Reveal>
      <section id="webhooks" className="mt-12 scroll-mt-20" aria-labelledby="webhooks-title">
        <h2 id="webhooks-title" className="text-lg font-semibold tracking-tight">
          {t.webhooks.title}
        </h2>
        <p className="mt-1 text-[13px] text-muted">{t.webhooks.description}</p>
        <div className="mt-5">
          <Reveal fallback={<Skeleton className="h-40" />}>
            <Webhooks />
          </Reveal>
        </div>
      </section>
      <section id="activity" className="mt-12 scroll-mt-20" aria-labelledby="activity-title">
        <h2 id="activity-title" className="text-lg font-semibold tracking-tight">
          {t.overview.developersTitle}
        </h2>
        <p className="mt-1 text-[13px] text-muted">{t.overview.developersHelp}</p>
        <div className="mt-5">
          <Reveal fallback={<Skeleton className="h-64" />}>
            <ApiActivity />
          </Reveal>
        </div>
      </section>
    </>
  );
}

async function Keys() {
  const [environment, { t }] = await Promise.all([currentEnvironment(), getMessages()]);
  let keys: ApiKey[];
  try {
    keys = await backendJson<ApiKey[]>("api-keys");
  } catch (e) {
    return <ErrorCard message={errorMessage(e, t)} />;
  }
  // Changing the environment shows that environment's keys
  return <KeysManager key={environment} environment={environment} initial={keys} />;
}

async function Webhooks() {
  const [environment, { t }] = await Promise.all([currentEnvironment(), getMessages()]);
  let settings: WebhookSettings;
  try {
    settings = await backendJson<WebhookSettings>(`webhooks?environment=${environment}`);
  } catch (e) {
    return <ErrorCard message={errorMessage(e, t)} />;
  }
  // Changing the environment shows the other endpoint from scratch
  return <WebhooksManager key={environment} environment={environment} initial={settings} />;
}
