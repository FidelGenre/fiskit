"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import type { ReactNode } from "react";
import { BookOpen, KeyRound, LayoutGrid, PlugZap, ScrollText, ShieldCheck } from "lucide-react";
import { cn } from "@/lib/utils";
import { Logo } from "@/components/brand/logo";

export { Logo };

const NAVEGACION = [
  { href: "/dashboard", etiqueta: "Overview", icono: LayoutGrid },
  { href: "/dashboard/connect", etiqueta: "Conectar con ARCA", icono: PlugZap },
  { href: "/dashboard/keys", etiqueta: "API Keys", icono: KeyRound },
  { href: "/dashboard/credentials", etiqueta: "Certificados", icono: ShieldCheck },
  { href: "/dashboard/logs", etiqueta: "Logs", icono: ScrollText },
] as const;

function activo(pathname: string, href: string) {
  return href === "/dashboard" ? pathname === href : pathname.startsWith(href);
}

/** @param empresa tarjeta con la empresa de la sesión; la arma el servidor (server-rendered company card) */
export function Sidebar({ empresa }: { empresa: ReactNode }) {
  const pathname = usePathname();
  return (
    <aside className="sticky top-0 hidden h-screen w-60 shrink-0 flex-col border-r border-border bg-background md:flex">
      <div className="flex h-14 items-center border-b border-border px-4">
        <Logo />
      </div>
      <nav className="flex flex-1 flex-col gap-0.5 p-3" aria-label="Secciones">
        <p className="px-2 pb-2 pt-1 text-[11px] font-medium uppercase tracking-wider text-subtle">Desarrolladores</p>
        {NAVEGACION.map(({ href, etiqueta, icono: Icono }) => {
          const esActivo = activo(pathname, href);
          return (
            <Link
              key={href}
              href={href}
              aria-current={esActivo ? "page" : undefined}
              className={cn(
                "group relative flex h-9 items-center gap-2.5 rounded-md px-2.5 text-sm transition-colors",
                esActivo ? "bg-surface-raised text-foreground" : "text-muted hover:bg-surface hover:text-foreground",
              )}
            >
              {esActivo && <span className="absolute inset-y-2 -left-3 w-0.5 rounded-full bg-foreground" aria-hidden />}
              <Icono className={cn("h-4 w-4", esActivo ? "text-foreground" : "text-subtle group-hover:text-muted")} />
              {etiqueta}
            </Link>
          );
        })}
      </nav>
      <div className="border-t border-border p-3">
        <a
          href="http://localhost:8080/swagger-ui.html"
          target="_blank"
          rel="noreferrer"
          className="flex h-9 items-center gap-2.5 rounded-md px-2.5 text-sm text-muted transition-colors hover:bg-surface hover:text-foreground"
        >
          <BookOpen className="h-4 w-4 text-subtle" />
          Referencia de la API
        </a>
        {empresa}
      </div>
    </aside>
  );
}

/** Navegación horizontal para pantallas angostas, donde la barra lateral no entra. */
export function MobileNav() {
  const pathname = usePathname();
  return (
    <nav className="flex gap-1 overflow-x-auto border-b border-border px-4 py-2 md:hidden" aria-label="Secciones">
      {NAVEGACION.map(({ href, etiqueta, icono: Icono }) => (
        <Link
          key={href}
          href={href}
          className={cn(
            "flex h-8 shrink-0 items-center gap-1.5 rounded-md px-2.5 text-[13px]",
            activo(pathname, href) ? "bg-surface-raised text-foreground" : "text-muted",
          )}
        >
          <Icono className="h-3.5 w-3.5" />
          {etiqueta}
        </Link>
      ))}
    </nav>
  );
}
