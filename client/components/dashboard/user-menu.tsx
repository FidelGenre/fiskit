"use client";

import { useEffect, useRef, useState } from "react";
import { LogOut } from "lucide-react";
import { cerrarSesion } from "@/app/auth-actions";
import { iniciales } from "@/lib/utils";

/** Menú de la persona: quién está conectado y cerrar sesión. / User menu: who is signed in, and log out. */
export function UserMenu({ nombre, email }: { nombre: string; email: string }) {
  const [abierto, setAbierto] = useState(false);
  const contenedor = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!abierto) return;
    const cerrarAfuera = (evento: MouseEvent) => {
      if (!contenedor.current?.contains(evento.target as Node)) setAbierto(false);
    };
    const cerrarConEscape = (evento: KeyboardEvent) => {
      if (evento.key === "Escape") setAbierto(false);
    };
    document.addEventListener("mousedown", cerrarAfuera);
    document.addEventListener("keydown", cerrarConEscape);
    return () => {
      document.removeEventListener("mousedown", cerrarAfuera);
      document.removeEventListener("keydown", cerrarConEscape);
    };
  }, [abierto]);

  return (
    <div ref={contenedor} className="relative">
      <button
        type="button"
        onClick={() => setAbierto((valor) => !valor)}
        aria-expanded={abierto}
        aria-haspopup="menu"
        aria-label={`Cuenta de ${nombre}`}
        className="grid h-8 w-8 place-items-center rounded-full bg-gradient-to-br from-[#3987e5] to-[#6250d6] text-[11px] font-semibold text-white transition-shadow hover:ring-2 hover:ring-border-strong focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent/60"
      >
        {iniciales(nombre)}
      </button>
      {abierto && (
        <div
          role="menu"
          className="absolute right-0 top-10 z-20 w-60 rounded-lg border border-border bg-surface p-1 shadow-[0_8px_30px_rgb(0_0_0/0.4)]"
        >
          <div className="px-3 py-2">
            <p className="truncate text-sm font-medium">{nombre}</p>
            <p className="truncate text-[12px] text-subtle">{email}</p>
          </div>
          <div className="my-1 h-px bg-border" />
          <form action={cerrarSesion}>
            <button
              type="submit"
              role="menuitem"
              className="flex h-9 w-full items-center gap-2 rounded-md px-3 text-sm text-muted transition-colors hover:bg-surface-raised hover:text-foreground"
            >
              <LogOut className="h-4 w-4" aria-hidden />
              Cerrar sesión
            </button>
          </form>
        </div>
      )}
    </div>
  );
}
