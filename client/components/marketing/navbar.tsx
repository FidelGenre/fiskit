"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { Menu, X } from "lucide-react";
import { Logo } from "@/components/brand/logo";
import { cn } from "@/lib/utils";

const ENLACES = [
  { href: "#producto", etiqueta: "Producto" },
  { href: "#como-funciona", etiqueta: "Cómo funciona" },
  { href: "#precios", etiqueta: "Precios" },
  { href: "#faq", etiqueta: "FAQ" },
];

export function Navbar() {
  const [abierto, setAbierto] = useState(false);
  const [desplazado, setDesplazado] = useState(false);

  useEffect(() => {
    const alDesplazar = () => setDesplazado(window.scrollY > 8);
    alDesplazar();
    window.addEventListener("scroll", alDesplazar, { passive: true });
    return () => window.removeEventListener("scroll", alDesplazar);
  }, []);

  return (
    <header
      className={cn(
        "sticky top-0 z-50 border-b transition-colors duration-300",
        desplazado || abierto ? "border-border bg-background/95" : "border-transparent",
      )}
    >
      <div className="mx-auto flex h-16 max-w-6xl items-center justify-between px-4 sm:px-6">
        <Link href="/" aria-label="Inicio">
          <Logo />
        </Link>

        <nav className="hidden items-center gap-1 md:flex" aria-label="Principal">
          {ENLACES.map((enlace) => (
            <a
              key={enlace.href}
              href={enlace.href}
              className="rounded-md px-3 py-2 text-sm text-muted transition-colors hover:text-foreground"
            >
              {enlace.etiqueta}
            </a>
          ))}
          <a
            href="http://localhost:8080/swagger-ui.html"
            target="_blank"
            rel="noreferrer"
            className="rounded-md px-3 py-2 text-sm text-muted transition-colors hover:text-foreground"
          >
            Docs
          </a>
        </nav>

        <div className="hidden items-center gap-2 md:flex">
          <Link href="/login" className="rounded-md px-3 py-2 text-sm text-muted transition-colors hover:text-foreground">
            Ingresar
          </Link>
          <Link
            href="/signup"
            className="inline-flex h-9 items-center rounded-md bg-foreground px-4 text-sm font-medium text-background transition-all hover:bg-foreground/90 active:scale-[0.98]"
          >
            Empezar gratis
          </Link>
        </div>

        <button
          type="button"
          className="grid h-9 w-9 place-items-center rounded-md text-muted hover:text-foreground md:hidden"
          aria-label={abierto ? "Cerrar menú" : "Abrir menú"}
          aria-expanded={abierto}
          onClick={() => setAbierto((a) => !a)}
        >
          {abierto ? <X className="h-5 w-5" /> : <Menu className="h-5 w-5" />}
        </button>
      </div>

      {abierto && (
        <nav className="border-t border-border px-4 pb-4 pt-2 md:hidden" aria-label="Principal">
          {ENLACES.map((enlace) => (
            <a
              key={enlace.href}
              href={enlace.href}
              onClick={() => setAbierto(false)}
              className="block rounded-md px-2 py-2.5 text-sm text-muted hover:text-foreground"
            >
              {enlace.etiqueta}
            </a>
          ))}
          <div className="mt-3 grid grid-cols-2 gap-2">
            <Link href="/login" className="flex h-10 items-center justify-center rounded-md border border-border text-sm">
              Ingresar
            </Link>
            <Link
              href="/signup"
              className="flex h-10 items-center justify-center rounded-md bg-foreground text-sm font-medium text-background"
            >
              Empezar gratis
            </Link>
          </div>
        </nav>
      )}
    </header>
  );
}
