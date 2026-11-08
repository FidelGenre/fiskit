import Link from "next/link";
import { Logo } from "@/components/brand/logo";

const COLUMNS = [
  {
    title: "Producto",
    links: [
      { href: "#producto", text: "Funciones" },
      { href: "#precios", text: "Precios" },
      { href: "/dashboard", text: "Dashboard" },
    ],
  },
  {
    title: "Desarrolladores",
    links: [
      { href: "http://localhost:8080/swagger-ui.html", text: "Referencia de la API" },
      { href: "#como-funciona", text: "Primeros pasos" },
      { href: "/dashboard/logs", text: "Logs" },
    ],
  },
  {
    title: "Ayuda",
    links: [{ href: "#faq", text: "Preguntas frecuentes" }],
  },
];

export function Footer() {
  return (
    <footer className="border-t border-border">
      <div className="mx-auto grid max-w-6xl gap-10 px-4 py-14 sm:px-6 md:grid-cols-[1.5fr_repeat(3,1fr)]">
        <div>
          <Logo />
          <p className="mt-4 max-w-xs text-sm text-muted">Facturación electrónica de ARCA para equipos de producto.</p>
        </div>
        {COLUMNS.map((column) => (
          <div key={column.title}>
            <p className="text-sm font-medium">{column.title}</p>
            <ul className="mt-4 space-y-2.5">
              {column.links.map((link) => (
                <li key={link.text}>
                  <Link href={link.href} className="text-sm text-muted transition-colors hover:text-foreground">
                    {link.text}
                  </Link>
                </li>
              ))}
            </ul>
          </div>
        ))}
      </div>
      <div className="border-t border-border">
        <p className="mx-auto max-w-6xl px-4 py-6 text-xs text-subtle sm:px-6">
          Servicio independiente, sin afiliación con ARCA (ex AFIP), organismo del Estado argentino.
        </p>
      </div>
    </footer>
  );
}
