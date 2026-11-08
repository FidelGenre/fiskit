import { Suspense } from "react";
import type { Metadata } from "next";
import { getMessages } from "@/lib/i18n/server";
import { PageHeader } from "@/components/dashboard/page-header";
import { ConnectWizard } from "@/components/dashboard/connect-wizard";
import { ErrorCard } from "@/components/dashboard/error-card";
import { Skeleton } from "@/components/ui/skeleton";
import { currentAccount } from "@/lib/auth";
import { backendJson, errorMessage } from "@/lib/backend";
import { currentEnvironment } from "@/lib/environment";
import type { AuthoritySettings, Credential } from "@/lib/types";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: t.connect.title };
}

export default async function ConnectPage() {
  const { t } = await getMessages();
  return (
    <>
      <PageHeader
        title={t.connect.title}
        description={t.connect.description}
      />
      <Suspense fallback={<Skeleton className="h-[720px]" />}>
        <Wizard />
      </Suspense>
    </>
  );
}

async function Wizard() {
  const [environment, { t }] = await Promise.all([currentEnvironment(), getMessages()]);
  let settings: AuthoritySettings;
  let credentials: Credential[];
  try {
    [settings, credentials] = await Promise.all([
      backendJson<AuthoritySettings>("authority/settings"),
      backendJson<Credential[]>("credentials"),
    ]);
  } catch (e) {
    return <ErrorCard message={errorMessage(e, t)} />;
  }
  const account = await currentAccount();
  const activeCredential = credentials.find((c) => c.environment === environment && c.status === "active") ?? null;
  return (
    <ConnectWizard
      // Changing the environment restarts the wizard from scratch
      key={environment}
      environment={environment}
      companyName={account?.company_name ?? ""}
      settings={settings}
      activeCredential={activeCredential}
    />
  );
}
