import Link from "next/link";
import {
  ArrowRight,
  Check,
  FileKey2,
  FlaskConical,
  KeyRound,
  Layers,
  LockKeyhole,
  RefreshCcw,
  Repeat,
  ShieldCheck,
  Zap,
} from "lucide-react";
import type { ReactNode } from "react";
import { cn } from "@/lib/utils";
import { NOMBRE_PRODUCTO } from "@/lib/marca";

function Encabezado({ etiqueta, titulo, descripcion }: { etiqueta: string; titulo: string; descripcion: string }) {
  return (
    <div className="mx-auto max-w-2xl text-center">
      <p className="font-mono text-xs uppercase tracking-[0.18em] text-accent">{etiqueta}</p>
      <h2 className="mt-3 text-balance text-3xl font-semibold tracking-tight sm:text-4xl">{titulo}</h2>
      <p className="mt-4 text-pretty text-muted">{descripcion}</p>
    </div>
  );
}

/* ---------------------------------------------------------------- Antes y después */

const SOAP = `<soap:Envelope xmlns:soap="…" xmlns:ar="http://ar.gov.afip.dif.FEV1/">
  <soap:Body>
    <ar:FECAESolicitar>
      <ar:Auth>
        <ar:Token>PD94bWwgdmVyc2lvbj0iMS4wIi…</ar:Token>
        <ar:Sign>dGhpcyBpcyBhIENNUyBzaWduYX…</ar:Sign>
        <ar:Cuit>20123456789</ar:Cuit>
      </ar:Auth>
      <ar:FeCAEReq>
        <ar:FeCabReq>
          <ar:CantReg>1</ar:CantReg><ar:PtoVta>3</ar:PtoVta><ar:CbteTipo>6</ar:CbteTipo>
        </ar:FeCabReq>
        <ar:FeDetReq><ar:FECAEDetRequest>
          <ar:Concepto>1</ar:Concepto><ar:DocTipo>96</ar:DocTipo>
          <ar:CbteDesde>1842</ar:CbteDesde><ar:CbteHasta>1842</ar:CbteHasta>
          <ar:CondicionIVAReceptorId>5</ar:CondicionIVAReceptorId>
          …
        </ar:FECAEDetRequest></ar:FeDetReq>
      </ar:FeCAEReq>
    </ar:FECAESolicitar>
  </soap:Body>
</soap:Envelope>`;

export function Comparacion() {
  return (
    <section className="mx-auto max-w-6xl px-4 py-24 sm:px-6">
      <Encabezado
        etiqueta="Sin SOAP"
        titulo="Lo que ARCA te pide, y lo que te pedimos nosotros"
        descripcion="Antes de este XML tenés que firmar un ticket CMS con tu certificado, pedirlo a WSAA, guardarlo 12 horas y consultar el último número autorizado."
      />
      <div className="mt-12 grid gap-4 lg:grid-cols-2">
        <div className="min-w-0 rounded-xl border border-border bg-surface/60">
          <div className="flex items-center justify-between border-b border-border px-4 py-3">
            <span className="text-[13px] text-muted">Directo contra WSFEv1</span>
            <span className="font-mono text-[11px] text-subtle">SOAP 1.1 · XML · CMS</span>
          </div>
          <pre className="max-h-[360px] overflow-auto p-4 font-mono text-[11.5px] leading-relaxed text-subtle">
            <code>{SOAP}</code>
          </pre>
        </div>
        <div className="flex min-w-0 flex-col rounded-xl border border-accent/30 bg-surface shadow-[0_0_60px_-20px_rgb(57_135_229/0.35)]">
          <div className="flex items-center justify-between border-b border-border px-4 py-3">
            <span className="text-[13px] text-foreground">Con {NOMBRE_PRODUCTO}</span>
            <span className="font-mono text-[11px] text-subtle">REST · JSON</span>
          </div>
          <pre className="overflow-auto p-4 font-mono text-[12.5px] leading-relaxed text-foreground/85">
            <code>{`POST /v1/invoices
{
  "point_of_sale": 3,
  "voucher_type": "invoice_b",
  "receiver": { "document_type": "dni",
                "document_number": 30111222,
                "vat_condition_id": 5 },
  "amounts": { "total": 12100, "net": 10000, "vat": 2100 }
}`}</code>
          </pre>
          <p className="mt-auto border-t border-border px-4 py-3 text-[13px] text-muted">
            El certificado, el ticket de acceso y la numeración quedan de nuestro lado.
          </p>
        </div>
      </div>
    </section>
  );
}

/* ---------------------------------------------------------------- Producto */

const FUNCIONES: { icono: typeof Zap; titulo: string; texto: string; clase?: string }[] = [
  {
    icono: Repeat,
    titulo: "Idempotencia como en Stripe",
    texto:
      "Mandá el mismo Idempotency-Key cuantas veces quieras: nunca se emite un comprobante duplicado, aunque se corte la conexión a mitad de camino.",
    clase: "md:col-span-2",
  },
  {
    icono: RefreshCcw,
    titulo: "Reconciliación automática",
    texto: "Si ARCA no responde, consultamos el comprobante antes de reintentar.",
  },
  {
    icono: Zap,
    titulo: "Tickets de WSAA reutilizados",
    texto: "Un ticket por certificado cada 12 horas, compartido entre servidores y con las esperas que exige ARCA tras un error.",
  },
  {
    icono: LockKeyhole,
    titulo: "Certificados cifrados",
    texto: "Tu certificado y tu clave privada se guardan con AES-256-GCM y una clave distinta por empresa.",
  },
  {
    icono: Layers,
    titulo: "Numeración sin colisiones",
    texto:
      "Las emisiones simultáneas del mismo punto de venta se ordenan solas: cada comprobante recibe el número que ARCA espera.",
    clase: "md:col-span-2",
  },
  {
    icono: FlaskConical,
    titulo: "Test y producción",
    texto: "Claves sk_test para homologación y sk_live para producción, como en cualquier API moderna.",
  },
  {
    icono: ShieldCheck,
    titulo: "Aislamiento por empresa",
    texto: "Row Level Security en la base: los datos de cada cliente quedan separados en la propia base, no solo en el código.",
    clase: "md:col-span-2",
  },
  {
    icono: FileKey2,
    titulo: "Errores legibles",
    texto: "Cada error tiene un código estable, el campo que lo causó y los mensajes originales de ARCA.",
    clase: "md:col-span-2",
  },
];

export function Funciones() {
  return (
    <section id="producto" className="mx-auto max-w-6xl scroll-mt-20 px-4 py-24 sm:px-6">
      <Encabezado
        etiqueta="Producto"
        titulo="La parte difícil de ARCA, resuelta"
        descripcion="Pensada para equipos que facturan desde su propio software y no quieren mantener una integración SOAP."
      />
      <div className="mt-12 grid gap-4 md:grid-cols-4">
        {FUNCIONES.map(({ icono: Icono, titulo, texto, clase }) => (
          <div
            key={titulo}
            className={cn(
              "group relative overflow-hidden rounded-xl border border-border bg-surface p-6 transition-colors hover:border-border-strong",
              clase,
            )}
          >
            <div className="pointer-events-none absolute -right-10 -top-10 h-32 w-32 rounded-full bg-accent/0 blur-2xl transition-colors duration-500 group-hover:bg-accent/15" aria-hidden />
            <div className="grid h-9 w-9 place-items-center rounded-lg border border-border bg-surface-raised">
              <Icono className="h-4 w-4 text-foreground" aria-hidden />
            </div>
            <h3 className="mt-5 text-[15px] font-medium">{titulo}</h3>
            <p className="mt-2 text-sm leading-relaxed text-muted">{texto}</p>
          </div>
        ))}
      </div>
    </section>
  );
}

/* ---------------------------------------------------------------- Cómo funciona */

const PASOS: { icono: typeof Zap; titulo: string; texto: string; detalle: ReactNode }[] = [
  {
    icono: FileKey2,
    titulo: "Subí tu certificado",
    texto: "El .crt y la .key que generás en ARCA. Validamos que correspondan a tu CUIT antes de guardarlos.",
    detalle: <span className="font-mono">20-12345678-9 · vence 2027</span>,
  },
  {
    icono: KeyRound,
    titulo: "Creá una API key",
    texto: "Empezá con una clave de test contra la homologación de ARCA, sin riesgo fiscal.",
    detalle: <span className="font-mono">sk_test_4Fq9••••••••</span>,
  },
  {
    icono: Zap,
    titulo: "Emití",
    texto: "Un POST con JSON. Recibís el número de comprobante y el CAE en la misma respuesta.",
    detalle: <span className="font-mono">status: &quot;authorized&quot;</span>,
  },
];

export function ComoFunciona() {
  return (
    <section id="como-funciona" className="scroll-mt-20 border-y border-border bg-surface/40">
      <div className="mx-auto max-w-6xl px-4 py-24 sm:px-6">
        <Encabezado
          etiqueta="Cómo funciona"
          titulo="De cero a tu primer CAE en minutos"
          descripcion="Sin instalar librerías de ARCA ni manejar certificados en tu servidor."
        />
        <ol className="mt-12 grid gap-4 md:grid-cols-3">
          {PASOS.map(({ icono: Icono, titulo, texto, detalle }, i) => (
            <li key={titulo} className="relative rounded-xl border border-border bg-background p-6">
              <div className="flex items-center justify-between">
                <span className="font-mono text-xs text-subtle">0{i + 1}</span>
                <Icono className="h-4 w-4 text-muted" aria-hidden />
              </div>
              <h3 className="mt-6 text-lg font-medium">{titulo}</h3>
              <p className="mt-2 text-sm leading-relaxed text-muted">{texto}</p>
              <div className="mt-5 rounded-md border border-border bg-surface px-3 py-2 text-xs text-muted">{detalle}</div>
            </li>
          ))}
        </ol>
      </div>
    </section>
  );
}

/* ---------------------------------------------------------------- Precios */

/** Los montos los define el negocio: se completan acá cuando estén decididos. */
const PLANES = [
  {
    nombre: "Test",
    precio: "Gratis",
    detalle: "Para integrar y probar",
    incluye: ["Homologación de ARCA ilimitada", "Claves sk_test", "Panel de desarrolladores", "Logs de cada factura"],
    cta: "Empezar gratis",
    destacado: false,
  },
  {
    nombre: "Startup",
    precio: "A definir",
    detalle: "Hasta 1.000 facturas por mes",
    incluye: ["Todo lo de Test", "Claves sk_live de producción", "Reconciliación automática", "Soporte por email"],
    cta: "Empezar",
    destacado: true,
  },
  {
    nombre: "Empresa",
    precio: "A medida",
    detalle: "Volumen alto y varios CUIT",
    incluye: ["Todo lo de Startup", "Volumen a medida", "Varios CUIT por cuenta", "Acuerdo de nivel de servicio"],
    cta: "Hablemos",
    destacado: false,
  },
];

export function Precios() {
  return (
    <section id="precios" className="mx-auto max-w-6xl scroll-mt-20 px-4 py-24 sm:px-6">
      <Encabezado
        etiqueta="Precios"
        titulo="Pagás cuando facturás en serio"
        descripcion="La homologación es gratis. Producción se cobra por volumen mensual."
      />
      <div className="mt-12 grid gap-4 lg:grid-cols-3">
        {PLANES.map((plan) => (
          <div
            key={plan.nombre}
            className={cn(
              "relative flex flex-col rounded-xl border p-6",
              plan.destacado
                ? "border-accent/40 bg-surface shadow-[0_0_80px_-30px_rgb(57_135_229/0.5)]"
                : "border-border bg-surface/60",
            )}
          >
            {plan.destacado && (
              <span className="absolute -top-3 left-6 rounded-full border border-accent/40 bg-background px-2.5 py-0.5 text-[11px] font-medium text-foreground">
                Más elegido
              </span>
            )}
            <h3 className="text-sm font-medium text-muted">{plan.nombre}</h3>
            <p className="mt-3 text-3xl font-semibold tracking-tight">{plan.precio}</p>
            <p className="mt-1 text-sm text-subtle">{plan.detalle}</p>
            <ul className="mt-6 space-y-2.5 text-sm">
              {plan.incluye.map((item) => (
                <li key={item} className="flex items-start gap-2.5">
                  <Check className="mt-0.5 h-4 w-4 shrink-0 text-good" aria-hidden />
                  <span className="text-muted">{item}</span>
                </li>
              ))}
            </ul>
            <Link
              href="/signup"
              className={cn(
                "mt-8 inline-flex h-10 items-center justify-center rounded-md text-sm font-medium transition-all active:scale-[0.98]",
                plan.destacado
                  ? "bg-foreground text-background hover:bg-foreground/90"
                  : "border border-border text-foreground hover:border-border-strong hover:bg-surface-raised",
              )}
            >
              {plan.cta}
            </Link>
          </div>
        ))}
      </div>
    </section>
  );
}

/* ---------------------------------------------------------------- FAQ */

const PREGUNTAS = [
  {
    pregunta: "¿Necesito mi propio certificado de ARCA?",
    respuesta:
      "Sí. Emitís con tu CUIT, así que el certificado es tuyo: lo generás en ARCA, autorizás el servicio de facturación electrónica y lo subís en el panel. Nosotros firmamos en tu nombre.",
  },
  {
    pregunta: "¿Qué comprobantes puedo emitir?",
    respuesta:
      "Facturas, notas de débito y notas de crédito de clases A, B y C por WSFEv1, con productos, servicios o ambos, en pesos o moneda extranjera.",
  },
  {
    pregunta: "¿Qué pasa si ARCA está caído?",
    respuesta:
      "Si ARCA no llegó a recibir la factura, respondemos 503 y podés reintentar con la misma Idempotency-Key. Si no sabemos si la recibió, la marcamos para reconciliar y la consultamos antes de volver a emitir: nunca se duplica.",
  },
  {
    pregunta: "¿Ya está contemplada la RG 5616?",
    respuesta:
      "Sí. La condición frente al IVA del receptor (CondicionIVAReceptorId) es un campo obligatorio de la API, así que tus facturas ya salen con el dato.",
  },
  {
    pregunta: "¿Cómo protegen mi certificado?",
    respuesta:
      "Se cifra con AES-256-GCM con una clave propia de tu cuenta, que a su vez está protegida por una clave maestra. Nunca se vuelve a mostrar, ni siquiera a vos.",
  },
];

export function Faq() {
  return (
    <section id="faq" className="mx-auto max-w-3xl scroll-mt-20 px-4 py-24 sm:px-6">
      <Encabezado etiqueta="FAQ" titulo="Preguntas frecuentes" descripcion="Si te queda alguna duda, escribinos." />
      <div className="mt-12 divide-y divide-border rounded-xl border border-border bg-surface/60">
        {PREGUNTAS.map(({ pregunta, respuesta }) => (
          <details key={pregunta} className="group px-5 [&_summary::-webkit-details-marker]:hidden">
            <summary className="flex cursor-pointer list-none items-center justify-between gap-4 py-4 text-[15px] font-medium">
              {pregunta}
              <span className="grid h-6 w-6 shrink-0 place-items-center rounded-full border border-border text-muted transition-transform group-open:rotate-45" aria-hidden>
                +
              </span>
            </summary>
            <p className="pb-5 text-sm leading-relaxed text-muted">{respuesta}</p>
          </details>
        ))}
      </div>
    </section>
  );
}

/* ---------------------------------------------------------------- Cierre */

export function LlamadoFinal() {
  return (
    <section className="mx-auto max-w-6xl px-4 pb-24 sm:px-6">
      <div className="relative overflow-hidden rounded-2xl border border-border bg-surface px-6 py-16 text-center">
        <div className="pointer-events-none absolute inset-0 bg-[radial-gradient(ellipse_at_bottom,rgb(57_135_229/0.22),transparent_60%)]" aria-hidden />
        <h2 className="relative text-balance text-3xl font-semibold tracking-tight sm:text-4xl">
          Dejá de pelear con SOAP
        </h2>
        <p className="relative mx-auto mt-4 max-w-xl text-muted">
          Creá una clave de test y emití tu primera factura en homologación hoy.
        </p>
        <Link
          href="/signup"
          className="group relative mt-8 inline-flex h-11 items-center gap-2 rounded-md bg-foreground px-5 text-sm font-medium text-background transition-all hover:bg-foreground/90 active:scale-[0.98]"
        >
          Empezar gratis
          <ArrowRight className="h-4 w-4 transition-transform group-hover:translate-x-0.5" aria-hidden />
        </Link>
      </div>
    </section>
  );
}
