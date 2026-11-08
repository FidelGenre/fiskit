import { Suspense } from "react";
import type { Metadata } from "next";
import { getMessages } from "@/lib/i18n/server";
import { PageHeader } from "@/components/dashboard/page-header";
import { CredentialsConfig } from "@/components/dashboard/credentials-config";
import { ErrorCard } from "@/components/dashboard/error-card";
import { Skeleton } from "@/components/ui/skeleton";
import { backendJson, errorMessage } from "@/lib/backend";
import type { Credential } from "@/lib/types";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: t.credentials.title };
}

export default async function CredentialsPage() {
  const { t } = await getMessages();
  return (
    <>
      <PageHeader
        title={t.credentials.title}
        description={t.credentials.description}
      />
      <Suspense fallback={<Skeleton className="h-[520px]" />}>
        <Settings />
      </Suspense>
    </>
  );
}

async function Settings() {
  const { t } = await getMessages();
  let credentials: Credential[];
  try {
    credentials = await backendJson<Credential[]>("credentials");
  } catch (e) {
    return <ErrorCard message={errorMessage(e, t)} />;
  }
  return <CredentialsConfig initial={credentials} />;
}
