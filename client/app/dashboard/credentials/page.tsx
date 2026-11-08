import { Suspense } from "react";
import { PageHeader } from "@/components/dashboard/page-header";
import { CredentialsConfig } from "@/components/dashboard/credentials-config";
import { ErrorCard } from "@/components/dashboard/error-card";
import { Skeleton } from "@/components/ui/skeleton";
import { backendJson, mensajeError } from "@/lib/backend";
import type { Credential } from "@/lib/types";

export const metadata = { title: "Certificados" };

export default function CredentialsPage() {
  return (
    <>
      <PageHeader
        titulo="Certificados"
        descripcion="El certificado y la clave privada con los que firmamos los pedidos a WSAA en tu nombre."
      />
      <Suspense fallback={<Skeleton className="h-[520px]" />}>
        <Configuracion />
      </Suspense>
    </>
  );
}

async function Configuracion() {
  let credenciales: Credential[];
  try {
    credenciales = await backendJson<Credential[]>("credentials");
  } catch (e) {
    return <ErrorCard mensaje={mensajeError(e)} />;
  }
  return <CredentialsConfig inicial={credenciales} />;
}
