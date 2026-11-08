import { Suspense } from "react";
import { PageHeader } from "@/components/dashboard/page-header";
import { ConnectWizard } from "@/components/dashboard/connect-wizard";
import { ErrorCard } from "@/components/dashboard/error-card";
import { Skeleton } from "@/components/ui/skeleton";
import { cuentaActual } from "@/lib/auth";
import { backendJson, mensajeError } from "@/lib/backend";
import { ambienteActual } from "@/lib/environment";
import type { AuthoritySettings, Credential } from "@/lib/types";

export const metadata = { title: "Conectar con ARCA" };

export default function ConnectPage() {
  return (
    <>
      <PageHeader
        titulo="Conectar con ARCA"
        descripcion="Cinco pasos para que podamos facturar en nombre de tu empresa. El ambiente se elige arriba a la derecha."
      />
      <Suspense fallback={<Skeleton className="h-[720px]" />}>
        <Asistente />
      </Suspense>
    </>
  );
}

async function Asistente() {
  const ambiente = await ambienteActual();
  let configuracion: AuthoritySettings;
  let credenciales: Credential[];
  try {
    [configuracion, credenciales] = await Promise.all([
      backendJson<AuthoritySettings>("authority/settings"),
      backendJson<Credential[]>("credentials"),
    ]);
  } catch (e) {
    return <ErrorCard mensaje={mensajeError(e)} />;
  }
  const cuenta = await cuentaActual();
  const activa = credenciales.find((c) => c.environment === ambiente && c.status === "active") ?? null;
  return (
    <ConnectWizard
      // Al cambiar de ambiente el asistente arranca de cero
      key={ambiente}
      ambiente={ambiente}
      razonSocial={cuenta?.company_name ?? ""}
      configuracion={configuracion}
      activa={activa}
    />
  );
}
