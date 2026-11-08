import { Suspense } from "react";
import { FlaskConical } from "lucide-react";
import { MobileNav, Sidebar, Logo } from "@/components/dashboard/sidebar";
import { EnvironmentSwitch } from "@/components/dashboard/environment-switch";
import { UserMenu } from "@/components/dashboard/user-menu";
import { VerifyBanner } from "@/components/dashboard/verify-banner";
import { Skeleton } from "@/components/ui/skeleton";
import { cuentaActual } from "@/lib/auth";
import { ambienteActual } from "@/lib/environment";
import { iniciales } from "@/lib/utils";

/**
 * Lee la cookie del ambiente y la cuenta de la sesión: datos de la petición, por eso va dentro de
 * Suspense. Si la sesión venció, cuentaActual() redirige al login.
 */
async function BarraSuperior() {
  const [ambiente, cuenta] = await Promise.all([ambienteActual(), cuentaActual()]);
  return (
    <>
      {cuenta && !cuenta.email_verified && <VerifyBanner email={cuenta.email} />}
      {ambiente === "test" && (
        <div className="flex items-center justify-center gap-2 border-b border-warning/20 bg-warning/[0.06] px-4 py-1.5 text-center text-xs text-foreground">
          <FlaskConical className="h-3.5 w-3.5 text-warning" aria-hidden />
          Modo test: las facturas van a la homologación de ARCA y no tienen validez fiscal.
        </div>
      )}
      <header className="flex h-14 items-center justify-between gap-4 border-b border-border px-4 sm:px-8">
        <div className="md:hidden">
          <Logo />
        </div>
        <p className="hidden min-w-0 truncate text-[13px] text-subtle md:block">
          {cuenta?.company_name ?? "Tu empresa"} / Panel de desarrolladores
        </p>
        <div className="flex items-center gap-3">
          <EnvironmentSwitch ambiente={ambiente} />
          {cuenta && <UserMenu nombre={cuenta.name} email={cuenta.email} />}
        </div>
      </header>
    </>
  );
}

/** Empresa de la sesión, al pie de la barra lateral. */
async function TarjetaEmpresa() {
  const cuenta = await cuentaActual();
  if (!cuenta) return null;
  return (
    <div className="mt-2 flex items-center gap-2.5 rounded-md border border-border bg-surface px-2.5 py-2">
      <div className="grid h-6 w-6 shrink-0 place-items-center rounded-full bg-gradient-to-br from-[#3987e5] to-[#6250d6] text-[10px] font-semibold">
        {iniciales(cuenta.company_name)}
      </div>
      <div className="min-w-0">
        <p className="truncate text-[13px] font-medium">{cuenta.company_name}</p>
        <p className="truncate text-[11px] text-subtle">{cuenta.email}</p>
      </div>
    </div>
  );
}

export default function DashboardLayout({ children }: LayoutProps<"/dashboard">) {
  return (
    <div className="flex min-h-screen">
      <Sidebar
        empresa={
          <Suspense fallback={<Skeleton className="mt-2 h-[46px]" />}>
            <TarjetaEmpresa />
          </Suspense>
        }
      />
      <div className="flex min-w-0 flex-1 flex-col">
        <Suspense fallback={<header className="h-14 border-b border-border" />}>
          <BarraSuperior />
        </Suspense>
        <MobileNav />
        <main className="bg-grid flex-1">
          <div className="mx-auto w-full max-w-6xl px-4 py-8 sm:px-8 sm:py-10">{children}</div>
        </main>
      </div>
    </div>
  );
}
