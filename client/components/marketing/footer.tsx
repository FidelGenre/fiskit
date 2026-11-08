import Link from "next/link";
import { Logo } from "@/components/brand/logo";

const COLUMNAS = [
  {
    titulo: "Producto",
    enlaces: [
      { href: "#producto", texto: "Funciones" },
      { href: "#precios", texto: "Precios" },
      { href: "/dashboard", texto: "Dashboard" },
    ],
  },
  {
    titulo: "Desarrolladores",
    enlaces: [
      { href: "http://localhost:8080/swagger-ui.html", texto: "Referencia de la API" },
      { href: "#como-funciona", texto: "Primeros pasos" },
      { href: "/dashboard/logs", texto: "Logs" },
    ],
  },
  {
    titulo: "Ayuda",
    enlaces: [{ href: "#faq", texto: "Preguntas frecuentes" }],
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
        {COLUMNAS.map((columna) => (
          <div key={columna.titulo}>
            <p className="text-sm font-medium">{columna.titulo}</p>
            <ul className="mt-4 space-y-2.5">
              {columna.enlaces.map((enlace) => (
                <li key={enlace.texto}>
                  <Link href={enlace.href} className="text-sm text-muted transition-colors hover:text-foreground">
                    {enlace.texto}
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
