"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { Building2, History } from "lucide-react";
import { cn } from "@/lib/utils";

const SECCIONES = [
  { href: "/admin", etiqueta: "Empresas", icono: Building2 },
  { href: "/admin/activity", etiqueta: "Actividad", icono: History },
] as const;

/** Pestañas del panel de admin. / Admin panel tabs. */
export function AdminNav() {
  const pathname = usePathname();
  return (
    <nav className="flex gap-1 overflow-x-auto" aria-label="Secciones del admin">
      {SECCIONES.map(({ href, etiqueta, icono: Icono }) => {
        const activo = href === "/admin" ? pathname === href : pathname.startsWith(href);
        return (
          <Link
            key={href}
            href={href}
            aria-current={activo ? "page" : undefined}
            className={cn(
              "flex h-8 shrink-0 items-center gap-1.5 rounded-md px-2.5 text-[13px] transition-colors",
              activo ? "bg-surface-raised text-foreground" : "text-muted hover:text-foreground",
            )}
          >
            <Icono className="h-3.5 w-3.5" aria-hidden />
            {etiqueta}
          </Link>
        );
      })}
    </nav>
  );
}
