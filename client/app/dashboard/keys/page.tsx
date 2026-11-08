import { Suspense } from "react";
import { PageHeader } from "@/components/dashboard/page-header";
import { KeysManager } from "@/components/dashboard/keys-manager";
import { ErrorCard } from "@/components/dashboard/error-card";
import { Skeleton } from "@/components/ui/skeleton";
import { backendJson, errorMessage } from "@/lib/backend";
import type { ApiKey } from "@/lib/types";

export const metadata = { title: "API Keys" };

export default function KeysPage() {
  return (
    <>
      <PageHeader
        title="API Keys"
        description="Autenticá tus peticiones con Authorization: Bearer sk_.... Cada clave pertenece a un ambiente."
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
  let keys: ApiKey[];
  try {
    keys = await backendJson<ApiKey[]>("api-keys");
  } catch (e) {
    return <ErrorCard message={errorMessage(e)} />;
  }
  return <KeysManager initial={keys} />;
}
