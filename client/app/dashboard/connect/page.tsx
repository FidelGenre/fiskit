import { Suspense } from "react";
import { PageHeader } from "@/components/dashboard/page-header";
import { ConnectWizard } from "@/components/dashboard/connect-wizard";
import { ErrorCard } from "@/components/dashboard/error-card";
import { Skeleton } from "@/components/ui/skeleton";
import { currentAccount } from "@/lib/auth";
import { backendJson, errorMessage } from "@/lib/backend";
import { currentEnvironment } from "@/lib/environment";
import type { AuthoritySettings, Credential } from "@/lib/types";

export const metadata = { title: "Conectar con ARCA" };

export default function ConnectPage() {
  return (
    <>
      <PageHeader
        title="Conectar con ARCA"
        description="Cinco pasos para que podamos facturar en nombre de tu empresa. El ambiente se elige arriba a la derecha."
      />
      <Suspense fallback={<Skeleton className="h-[720px]" />}>
        <Wizard />
      </Suspense>
    </>
  );
}

async function Wizard() {
  const environment = await currentEnvironment();
  let settings: AuthoritySettings;
  let credentials: Credential[];
  try {
    [settings, credentials] = await Promise.all([
      backendJson<AuthoritySettings>("authority/settings"),
      backendJson<Credential[]>("credentials"),
    ]);
  } catch (e) {
    return <ErrorCard message={errorMessage(e)} />;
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
