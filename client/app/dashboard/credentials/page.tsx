import { Suspense } from "react";
import { PageHeader } from "@/components/dashboard/page-header";
import { CredentialsConfig } from "@/components/dashboard/credentials-config";
import { ErrorCard } from "@/components/dashboard/error-card";
import { Skeleton } from "@/components/ui/skeleton";
import { backendJson, errorMessage } from "@/lib/backend";
import type { Credential } from "@/lib/types";

export const metadata = { title: "Certificados" };

export default function CredentialsPage() {
  return (
    <>
      <PageHeader
        title="Certificados"
        description="El certificado y la clave privada con los que firmamos los pedidos a WSAA en tu nombre."
      />
      <Suspense fallback={<Skeleton className="h-[520px]" />}>
        <Settings />
      </Suspense>
    </>
  );
}

async function Settings() {
  let credentials: Credential[];
  try {
    credentials = await backendJson<Credential[]>("credentials");
  } catch (e) {
    return <ErrorCard message={errorMessage(e)} />;
  }
  return <CredentialsConfig initial={credentials} />;
}
