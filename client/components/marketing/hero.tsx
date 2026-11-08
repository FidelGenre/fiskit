import Link from "next/link";
import { ArrowRight, BookOpen, CheckCircle2 } from "lucide-react";

const PEDIDO = [
  ["curl", " https://api.tu-dominio.com/v1/invoices \\"],
  ["  -H", ' "Authorization: Bearer sk_live_••••" \\'],
  ["  -H", ' "Idempotency-Key: venta-8812" \\'],
  ["  -d", " '{"],
] as const;

const CUERPO = `    "point_of_sale": 3,
    "voucher_type": "invoice_b",
    "concept": "products",
    "receiver": {
      "document_type": "dni",
      "document_number": 30111222,
      "vat_condition_id": 5
    },
    "amounts": { "total": 12100, "net": 10000, "vat": 2100 },
    "vat_breakdown": [
      { "rate": "21", "taxable_base": 10000, "amount": 2100 }
    ]
  }'`;

export function Hero() {
  return (
    <section className="relative overflow-hidden">
      {/* Halo y grilla de fondo */}
      <div className="pointer-events-none absolute inset-0 -z-10" aria-hidden>
        <div className="absolute left-1/2 top-[-180px] h-[520px] w-[900px] -translate-x-1/2 rounded-full bg-[radial-gradient(closest-side,rgb(57_135_229/0.28),transparent)] blur-2xl" />
        <div className="bg-grid absolute inset-0 [mask-image:radial-gradient(ellipse_at_top,black_30%,transparent_70%)]" />
      </div>

      <div className="mx-auto max-w-6xl px-4 pb-20 pt-16 sm:px-6 sm:pt-24">
        <div className="animate-entrada mx-auto max-w-3xl text-center">
          <a
            href="#faq"
            className="inline-flex items-center gap-2 rounded-full border border-border bg-surface/80 px-3 py-1 text-xs text-muted backdrop-blur transition-colors hover:border-border-strong hover:text-foreground"
          >
            <span className="h-1.5 w-1.5 rounded-full bg-good" aria-hidden />
            Preparada para la RG 5616: condición de IVA del receptor
            <ArrowRight className="h-3 w-3" aria-hidden />
          </a>
          <h1 className="mt-6 text-balance text-4xl font-semibold tracking-tight sm:text-6xl">
            Facturación electrónica de ARCA en{" "}
            <span className="bg-gradient-to-r from-foreground via-[#9ec5f4] to-accent bg-clip-text text-transparent">
              una sola llamada
            </span>
          </h1>
          <p className="mx-auto mt-5 max-w-2xl text-pretty text-base text-muted sm:text-lg">
            Mandás JSON y recibís el CAE. Nosotros nos ocupamos del SOAP, la firma con tu certificado, los tickets de
            WSAA, la numeración y las caídas de ARCA.
          </p>
          <div className="mt-8 flex flex-col items-center justify-center gap-3 sm:flex-row">
            <Link
              href="/signup"
              className="group inline-flex h-11 items-center gap-2 rounded-md bg-foreground px-5 text-sm font-medium text-background shadow-[0_0_0_1px_rgb(255_255_255/0.1),0_8px_30px_rgb(57_135_229/0.25)] transition-all hover:bg-foreground/90 active:scale-[0.98]"
            >
              Empezar gratis en homologación
              <ArrowRight className="h-4 w-4 transition-transform group-hover:translate-x-0.5" aria-hidden />
            </Link>
            <a
              href="http://localhost:8080/swagger-ui.html"
              target="_blank"
              rel="noreferrer"
              className="inline-flex h-11 items-center gap-2 rounded-md border border-border bg-surface/60 px-5 text-sm font-medium text-foreground backdrop-blur transition-colors hover:border-border-strong hover:bg-surface"
            >
              <BookOpen className="h-4 w-4 text-muted" aria-hidden />
              Ver la referencia de la API
            </a>
          </div>
        </div>

        <VistaCodigo />
      </div>
    </section>
  );
}

/** Pedido y respuesta reales del contrato de la API (los valores son de ejemplo). */
function VistaCodigo() {
  return (
    <div className="animate-entrada-lenta relative mx-auto mt-16 max-w-5xl">
      <div className="absolute -inset-px -z-10 rounded-2xl bg-gradient-to-b from-border-strong to-transparent" aria-hidden />
      <div className="grid overflow-hidden rounded-2xl border border-border bg-surface/90 shadow-[0_30px_80px_-20px_rgb(0_0_0/0.8)] backdrop-blur lg:grid-cols-[1.35fr_1fr]">
        <div className="min-w-0 border-b border-border lg:border-b-0 lg:border-r">
          <div className="flex items-center gap-2 border-b border-border px-4 py-3">
            <span className="h-2.5 w-2.5 rounded-full bg-border-strong" aria-hidden />
            <span className="h-2.5 w-2.5 rounded-full bg-border-strong" aria-hidden />
            <span className="h-2.5 w-2.5 rounded-full bg-border-strong" aria-hidden />
            <span className="ml-2 font-mono text-xs text-subtle">POST /v1/invoices</span>
          </div>
          <pre className="overflow-x-auto p-5 font-mono text-[12.5px] leading-relaxed">
            <code>
              {PEDIDO.map(([comando, resto]) => (
                <span key={comando + resto} className="block">
                  <span className="text-accent">{comando}</span>
                  <span className="text-muted">{resto}</span>
                </span>
              ))}
              <span className="text-foreground/85">{CUERPO}</span>
            </code>
          </pre>
        </div>
        <div className="min-w-0">
          <div className="flex items-center justify-between border-b border-border px-4 py-3">
            <span className="font-mono text-xs text-subtle">Respuesta</span>
            <span className="inline-flex items-center gap-1.5 rounded-full border border-good/30 px-2 py-0.5 font-mono text-[11px] text-foreground">
              <span className="h-1.5 w-1.5 rounded-full bg-good" aria-hidden />
              200 OK · 812 ms
            </span>
          </div>
          <pre className="overflow-x-auto p-5 font-mono text-[12.5px] leading-relaxed text-foreground/85">
            <code>{`{
  "id": "6f1c2a90-…",
  "object": "invoice",
  "status": "authorized",
  "voucher_type": "invoice_b",
  "point_of_sale": 3,
  "number": 1842,
  "cae": "76451234567890",
  "cae_due_date": "2026-11-17",
  "authority_observations": [],
  "authority_errors": []
}`}</code>
          </pre>
          <ul className="space-y-2 border-t border-border px-5 py-4 text-[13px] text-muted">
            {["Número correlativo asignado por nosotros", "Reintentos seguros con Idempotency-Key", "Errores de ARCA en JSON, nunca SOAP"].map(
              (texto) => (
                <li key={texto} className="flex items-center gap-2">
                  <CheckCircle2 className="h-3.5 w-3.5 shrink-0 text-good" aria-hidden />
                  {texto}
                </li>
              ),
            )}
          </ul>
        </div>
      </div>
    </div>
  );
}
