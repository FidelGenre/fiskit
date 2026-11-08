import { Suspense } from "react";
import type { Metadata } from "next";
import { getMessages } from "@/lib/i18n/server";
import { PageHeader } from "@/components/dashboard/page-header";
import { KeysManager } from "@/components/dashboard/keys-manager";
import { ErrorCard } from "@/components/dashboard/error-card";
import { Skeleton } from "@/components/ui/skeleton";
import { backendJson, errorMessage } from "@/lib/backend";
import type { ApiKey } from "@/lib/types";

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
      <Suspense
        fallback={
          <div className="flex flex-col gap-6">
            <Skeleton className="h-48" />
            <Skeleton className="h-48" />
          </div>
        }
      >
        <Keys />
      </Suspense>
    </>
  );
}

async function Keys() {
  const { t } = await getMessages();
  let keys: ApiKey[];
  try {
    keys = await backendJson<ApiKey[]>("api-keys");
  } catch (e) {
    return <ErrorCard message={errorMessage(e, t)} />;
  }
  return <KeysManager initial={keys} />;
}
