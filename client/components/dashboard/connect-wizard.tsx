"use client";

import { useState, type FormEvent, type ReactNode } from "react";
import Link from "next/link";
import {
  CircleCheck,
  CircleDashed,
  CircleMinus,
  CircleX,
  Download,
  ExternalLink,
  Loader2,
  LockKeyhole,
  PlugZap,
} from "lucide-react";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import { Input, Label } from "@/components/ui/input";
import { CopyButton } from "@/components/dashboard/copy-button";
import { Dropzone } from "@/components/dashboard/dropzone";
import type {
  ApiError,
  AuthoritySettings,
  CertificateRequest,
  ConnectionStep,
  ConnectionTest,
  Credential,
  Environment,
  PendingRequest,
} from "@/lib/types";
import { cn, cuitValido, formatearCuit, formatearFecha } from "@/lib/utils";

/** XX-XXXXXXXX-X mientras se escribe. */
function mascaraCuit(valor: string) {
  const d = valor.replace(/\D/g, "").slice(0, 11);
  if (d.length <= 2) return d;
  if (d.length <= 10) return `${d.slice(0, 2)}-${d.slice(2)}`;
  return `${d.slice(0, 2)}-${d.slice(2, 10)}-${d.slice(10)}`;
}

async function enviarJson<T>(ruta: string, metodo: "POST" | "PUT", cuerpo: unknown): Promise<{ ok: true; datos: T } | { ok: false; error: ApiError["error"] }> {
  try {
    const respuesta = await fetch(`/api/internal/${ruta}`, {
      method: metodo,
      headers: { "content-type": "application/json" },
      body: JSON.stringify(cuerpo),
    });
    const datos = await respuesta.json();
    return respuesta.ok ? { ok: true, datos: datos as T } : { ok: false, error: (datos as ApiError).error };
  } catch {
    return { ok: false, error: { type: "api_error", code: "network", message: "No se pudo conectar con el servidor" } };
  }
}

/** El backend usa un nombre neutro para el organismo; en el panel se muestra su nombre. */
function aArca(mensaje: string) {
  return mensaje.replace(/La autoridad fiscal/g, "ARCA").replace(/la autoridad fiscal/g, "ARCA");
}

function descargar(nombre: string, contenido: string) {
  const url = URL.createObjectURL(new Blob([contenido], { type: "application/pkcs10" }));
  const enlace = document.createElement("a");
  enlace.href = url;
  enlace.download = nombre;
  enlace.click();
  URL.revokeObjectURL(url);
}

export function ConnectWizard({
  ambiente,
  razonSocial,
  configuracion,
  activa: activaInicial,
}: {
  ambiente: Environment;
  razonSocial: string;
  configuracion: AuthoritySettings;
  activa: Credential | null;
}) {
  const [pendiente, setPendiente] = useState<PendingRequest | null>(
    configuracion.pending_requests.find((p) => p.environment === ambiente) ?? null,
  );
  const [csr, setCsr] = useState<CertificateRequest | null>(null);
  const [activa, setActiva] = useState<Credential | null>(activaInicial);
  const [prueba, setPrueba] = useState<ConnectionTest | null>(null);
  const [puntoGuardado, setPuntoGuardado] = useState<number | null>(configuracion.default_point_of_sale[ambiente]);

  const alias = pendiente?.alias ?? "fiskit";
  const produccion = ambiente === "live";

  return (
    <div className="grid grid-cols-1 gap-6 lg:grid-cols-[minmax(0,1fr)_300px]">
      <ol className="flex min-w-0 flex-col gap-4">
        <Paso
          numero={1}
          titulo="Generá el pedido de certificado"
          hecho={Boolean(pendiente || activa)}
          descripcion="Creamos la clave privada en nuestro servidor, cifrada, y te damos el archivo .csr para ARCA. La clave nunca sale de acá."
        >
          <PasoPedido
            ambiente={ambiente}
            razonSocialInicial={razonSocial}
            cuitInicial={pendiente?.cuit ?? activa?.cuit ?? ""}
            pendiente={pendiente}
            csr={csr}
            onGenerado={(nuevo, solicitud) => {
              setPendiente(nuevo);
              setCsr(solicitud);
            }}
          />
        </Paso>

        <Paso
          numero={2}
          titulo="Pedí el certificado en ARCA"
          hecho={Boolean(activa)}
          descripcion={
            produccion
              ? "Con tu CUIT y clave fiscal nivel 3, en arca.gob.ar."
              : "Con tu CUIT y clave fiscal, en arca.gob.ar. En homologación se usa WSASS, el autoservicio de certificados de prueba."
          }
        >
          <Instrucciones produccion={produccion} alias={alias} />
        </Paso>

        <Paso
          numero={3}
          titulo="Subí el certificado"
          hecho={Boolean(activa)}
          descripcion="Solo el archivo que te dio ARCA. La clave ya la tenemos del paso 1."
        >
          <PasoCertificado
            ambiente={ambiente}
            pendiente={pendiente}
            activa={activa}
            onSubido={(credencial) => {
              setActiva(credencial);
              setPendiente(null);
              setPrueba(null);
            }}
          />
        </Paso>

        <Paso
          numero={4}
          titulo="Probá la conexión"
          hecho={prueba?.ok ?? false}
          descripcion="Pedimos un permiso de acceso a ARCA con tu certificado y consultamos tus puntos de venta. No se emite ningún comprobante."
        >
          <PasoPrueba ambiente={ambiente} prueba={prueba} onResultado={setPrueba} habilitado={Boolean(activa)} />
        </Paso>

        <Paso
          numero={5}
          titulo="Elegí el punto de venta por defecto"
          hecho={puntoGuardado !== null}
          descripcion="Se usa cuando una factura llega a la API sin point_of_sale. Opcional."
        >
          <PasoPuntoVenta
            ambiente={ambiente}
            guardado={puntoGuardado}
            sugeridos={prueba?.points_of_sale.filter((p) => p.enabled).map((p) => p.number) ?? []}
            onGuardado={setPuntoGuardado}
          />
        </Paso>
      </ol>

      <aside className="flex h-fit flex-col gap-4 lg:sticky lg:top-6">
        <Card className="p-5">
          <p className="text-[13px] text-muted">Ambiente</p>
          <div className="mt-2">
            <Badge tone={produccion ? "good" : "warning"}>{produccion ? "Producción" : "Homologación"}</Badge>
          </div>
          <p className="mt-3 text-xs leading-relaxed text-subtle">
            {produccion
              ? "Los comprobantes tienen validez fiscal. Necesitás un certificado de producción, distinto al de homologación."
              : "Para probar sin validez fiscal. Cuando termines, cambiá a Producción arriba y repetí los pasos."}
          </p>
        </Card>
        <Card className="p-5">
          <p className="text-[13px] text-muted">¿Ya tenés certificado y clave?</p>
          <p className="mt-2 text-xs leading-relaxed text-subtle">
            Si los generaste vos con OpenSSL, subilos juntos y saltá al paso 4.
          </p>
          <Link href="/dashboard/credentials" className="mt-3 inline-flex text-[13px] text-foreground underline-offset-4 hover:underline">
            Subir certificado y clave
          </Link>
        </Card>
      </aside>
    </div>
  );
}

function Paso({
  numero,
  titulo,
  descripcion,
  hecho,
  children,
}: {
  numero: number;
  titulo: string;
  descripcion: string;
  hecho: boolean;
  children: ReactNode;
}) {
  return (
    <li>
      <Card className="p-5 sm:p-6">
        <div className="flex items-start gap-3">
          <span
            className={cn(
              "flex h-7 w-7 shrink-0 items-center justify-center rounded-full border text-xs font-medium",
              hecho ? "border-good/40 bg-good/10" : "border-border text-muted",
            )}
            aria-hidden
          >
            {hecho ? <CircleCheck className="h-4 w-4 text-good" /> : numero}
          </span>
          <div className="min-w-0 flex-1">
            <h2 className="text-sm font-medium">
              <span className="sr-only">Paso {numero}{hecho ? ", completo" : ""}: </span>
              {titulo}
            </h2>
            <p className="mt-1 text-[13px] leading-relaxed text-muted">{descripcion}</p>
            <div className="mt-4">{children}</div>
          </div>
        </div>
      </Card>
    </li>
  );
}

function Aviso({ tono, children }: { tono: "error" | "ok"; children: ReactNode }) {
  return (
    <p
      role={tono === "error" ? "alert" : "status"}
      className={cn(
        "rounded-md border px-4 py-2.5 text-sm",
        tono === "error" ? "border-critical/40 bg-critical/10" : "border-good/30 bg-good/10",
      )}
    >
      {children}
    </p>
  );
}

function PasoPedido({
  ambiente,
  razonSocialInicial,
  cuitInicial,
  pendiente,
  csr,
  onGenerado,
}: {
  ambiente: Environment;
  razonSocialInicial: string;
  cuitInicial: string;
  pendiente: PendingRequest | null;
  csr: CertificateRequest | null;
  onGenerado: (pendiente: PendingRequest, csr: CertificateRequest) => void;
}) {
  const [cuit, setCuit] = useState(mascaraCuit(cuitInicial));
  const [razonSocial, setRazonSocial] = useState(razonSocialInicial);
  const [alias, setAlias] = useState(pendiente?.alias ?? "fiskit");
  const [error, setError] = useState<{ campo?: string; mensaje: string } | null>(null);
  const [enviando, setEnviando] = useState(false);

  const cuitCompleto = cuit.replace(/\D/g, "").length === 11;
  const cuitInvalido = cuitCompleto && !cuitValido(cuit);
  const aliasInvalido = alias.length > 0 && !/^[A-Za-z0-9]{1,30}$/.test(alias);
  const listo = cuitCompleto && !cuitInvalido && razonSocial.trim() && alias && !aliasInvalido && !enviando;

  async function generar(evento: FormEvent) {
    evento.preventDefault();
    setEnviando(true);
    setError(null);
    const r = await enviarJson<CertificateRequest>("authority/certificate-requests", "POST", {
      environment: ambiente,
      cuit,
      company_name: razonSocial,
      alias,
    });
    setEnviando(false);
    if (!r.ok) {
      setError({ campo: r.error.param, mensaje: r.error.message });
      return;
    }
    descargar(r.datos.filename, r.datos.csr);
    const ahora = new Date();
    onGenerado(
      {
        environment: ambiente,
        cuit: cuit.replace(/\D/g, ""),
        alias,
        created_at: ahora.toISOString(),
        expires_at: new Date(ahora.getTime() + 30 * 86_400_000).toISOString(),
      },
      r.datos,
    );
  }

  return (
    <form onSubmit={generar} className="flex flex-col gap-4" noValidate>
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
        <div>
          <Label htmlFor="pedido-cuit">CUIT de la empresa</Label>
          <Input
            id="pedido-cuit"
            inputMode="numeric"
            autoComplete="off"
            placeholder="20-12345678-9"
            className="mt-2 font-mono"
            value={cuit}
            aria-invalid={cuitInvalido || error?.campo === "cuit"}
            aria-describedby="pedido-cuit-ayuda"
            onChange={(e) => setCuit(mascaraCuit(e.target.value))}
          />
          <p id="pedido-cuit-ayuda" className={cn("mt-1.5 text-xs", cuitInvalido || error?.campo === "cuit" ? "text-critical" : "text-subtle")}>
            {error?.campo === "cuit" ? error.mensaje : cuitInvalido ? "El dígito verificador no es válido" : "El que va a emitir las facturas."}
          </p>
        </div>
        <div>
          <Label htmlFor="pedido-alias">Alias</Label>
          <Input
            id="pedido-alias"
            autoComplete="off"
            className="mt-2 font-mono"
            value={alias}
            maxLength={30}
            aria-invalid={aliasInvalido || error?.campo === "alias"}
            aria-describedby="pedido-alias-ayuda"
            onChange={(e) => setAlias(e.target.value.trim())}
          />
          <p id="pedido-alias-ayuda" className={cn("mt-1.5 text-xs", aliasInvalido || error?.campo === "alias" ? "text-critical" : "text-subtle")}>
            {error?.campo === "alias" ? error.mensaje : "Solo letras y números. Usá el mismo en ARCA."}
          </p>
        </div>
      </div>
      <div>
        <Label htmlFor="pedido-razon">Razón social</Label>
        <Input
          id="pedido-razon"
          autoComplete="organization"
          className="mt-2"
          value={razonSocial}
          maxLength={100}
          aria-invalid={error?.campo === "company_name"}
          onChange={(e) => setRazonSocial(e.target.value)}
        />
        {error?.campo === "company_name" && <p className="mt-1.5 text-xs text-critical">{error.mensaje}</p>}
      </div>

      {error && !["cuit", "alias", "company_name"].includes(error.campo ?? "") && <Aviso tono="error">{error.mensaje}</Aviso>}

      {csr && (
        <div className="rounded-md border border-border bg-surface">
          <div className="flex items-center justify-between gap-2 border-b border-border px-3 py-1.5">
            <span className="truncate font-mono text-xs text-muted">{csr.filename}</span>
            <div className="flex items-center">
              <CopyButton valor={csr.csr} etiqueta="Copiar el pedido" />
              <Button type="button" variant="ghost" size="icon" aria-label="Descargar de nuevo" title="Descargar de nuevo" onClick={() => descargar(csr.filename, csr.csr)}>
                <Download className="h-4 w-4" />
              </Button>
            </div>
          </div>
          <pre className="max-h-28 overflow-auto px-3 py-2 font-mono text-[11px] leading-relaxed text-subtle">{csr.csr}</pre>
        </div>
      )}
      {pendiente && !csr && (
        <p className="text-xs text-subtle">
          Ya generaste un pedido para {formatearCuit(pendiente.cuit)} con el alias <span className="font-mono">{pendiente.alias}</span> el{" "}
          {formatearFecha(pendiente.created_at)}. Vale hasta el {formatearFecha(pendiente.expires_at)}. Si generás otro, el anterior deja de servir.
        </p>
      )}

      <div className="flex flex-col-reverse gap-3 sm:flex-row sm:items-center sm:justify-between">
        <p className="flex items-center gap-1.5 text-xs text-subtle">
          <LockKeyhole className="h-3.5 w-3.5 shrink-0" aria-hidden />
          RSA de 2048 bits, guardada con AES-256-GCM.
        </p>
        <Button type="submit" variant={pendiente ? "secondary" : "primary"} disabled={!listo}>
          {enviando ? <Loader2 className="h-4 w-4 animate-spin" /> : <Download className="h-4 w-4" />}
          {pendiente ? "Generar otro pedido" : "Generar y descargar .csr"}
        </Button>
      </div>
    </form>
  );
}

function Instrucciones({ produccion, alias }: { produccion: boolean; alias: string }) {
  const Alias = <span className="rounded bg-surface-raised px-1 font-mono text-[12px] text-foreground">{alias}</span>;
  const pasos: ReactNode[] = produccion
    ? [
        <>Entrá a ARCA con tu CUIT y clave fiscal nivel 3.</>,
        <>
          Abrí <strong className="font-medium text-foreground">Administración de Certificados Digitales</strong>. Si no aparece, sumalo
          desde el Administrador de Relaciones de Clave Fiscal.
        </>,
        <>
          Tocá <strong className="font-medium text-foreground">Agregar alias</strong>, escribí {Alias}, subí el archivo .csr y
          descargá el certificado que te da ARCA.
        </>,
        <>
          En el <strong className="font-medium text-foreground">Administrador de Relaciones de Clave Fiscal</strong>, creá una nueva
          relación con el servicio <strong className="font-medium text-foreground">Facturación Electrónica</strong> (está en ARCA,
          WebServices). Como representante elegí el computador fiscal {Alias}.
        </>,
        <>
          En <strong className="font-medium text-foreground">Administración de puntos de venta y domicilios</strong>, creá un punto de
          venta para web services: &quot;RECE para aplicativo y web services&quot; si sos responsable inscripto, o &quot;Factura
          Electrónica - Monotributo - Web Services&quot; si sos monotributista. Anotá el número.
        </>,
      ]
    : [
        <>Entrá a ARCA con tu CUIT y clave fiscal.</>,
        <>
          En el <strong className="font-medium text-foreground">Administrador de Relaciones de Clave Fiscal</strong>, sumá el servicio{" "}
          <strong className="font-medium text-foreground">WSASS - Autogestión Certificados Homologación</strong>. Si ya lo tenés,
          saltá este paso.
        </>,
        <>
          Abrí WSASS y entrá en <strong className="font-medium text-foreground">Nuevo Certificado</strong>. Como nombre poné {Alias} y
          pegá el contenido del .csr (el botón de copiar del paso 1). Guardá el certificado que aparece en un archivo .crt.
        </>,
        <>
          En WSASS, entrá en <strong className="font-medium text-foreground">Crear autorización a servicio</strong>: elegí {Alias},
          tu CUIT como representado y el servicio <span className="font-mono text-[12px]">wsfe</span>.
        </>,
        <>En homologación no hace falta crear un punto de venta: podés usar cualquier número, por ejemplo el 1.</>,
      ];
  return (
    <div>
      <ol className="flex flex-col gap-2.5">
        {pasos.map((paso, i) => (
          <li key={i} className="flex gap-3 text-[13px] leading-relaxed text-muted">
            <span className="mt-px font-mono text-xs text-subtle" aria-hidden>
              {String.fromCharCode(97 + i)}.
            </span>
            <span className="min-w-0">{paso}</span>
          </li>
        ))}
      </ol>
      <a
        href="https://www.arca.gob.ar/"
        target="_blank"
        rel="noreferrer"
        className="mt-4 inline-flex items-center gap-1.5 text-[13px] text-foreground underline-offset-4 hover:underline"
      >
        Ir a ARCA
        <ExternalLink className="h-3.5 w-3.5" aria-hidden />
      </a>
      <p className="mt-2 text-xs text-subtle">Los nombres de los menús pueden variar un poco en la web de ARCA.</p>
    </div>
  );
}

function PasoCertificado({
  ambiente,
  pendiente,
  activa,
  onSubido,
}: {
  ambiente: Environment;
  pendiente: PendingRequest | null;
  activa: Credential | null;
  onSubido: (credencial: Credential) => void;
}) {
  const [certificado, setCertificado] = useState<File | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [enviando, setEnviando] = useState(false);

  async function subir(evento: FormEvent) {
    evento.preventDefault();
    if (!certificado || !pendiente) return;
    setEnviando(true);
    setError(null);
    const datos = new FormData();
    datos.set("environment", ambiente);
    datos.set("cuit", pendiente.cuit);
    datos.set("certificate", certificado);
    try {
      const respuesta = await fetch("/api/internal/credentials", { method: "POST", body: datos });
      const cuerpo = await respuesta.json();
      if (!respuesta.ok) {
        setError(aArca((cuerpo as ApiError).error.message));
        return;
      }
      setCertificado(null);
      onSubido(cuerpo as Credential);
    } catch {
      setError("No se pudo conectar con el servidor");
    } finally {
      setEnviando(false);
    }
  }

  return (
    <div className="flex flex-col gap-4">
      {activa && (
        <Aviso tono="ok">
          Certificado activo de {formatearCuit(activa.cuit)}. Vence el {formatearFecha(activa.valid_until)}.
        </Aviso>
      )}
      {pendiente ? (
        <form onSubmit={subir} className="flex flex-col gap-4" noValidate>
          <Dropzone
            etiqueta={`Certificado de ${formatearCuit(pendiente.cuit)}`}
            ayuda=".crt, .pem o .cer · máx. 64 KB"
            extensiones={[".crt", ".pem", ".cer"]}
            archivo={certificado}
            error={error}
            onCambio={(archivo, e) => {
              setCertificado(archivo);
              setError(e);
            }}
          />
          <div className="flex justify-end">
            <Button type="submit" disabled={!certificado || enviando}>
              {enviando && <Loader2 className="h-4 w-4 animate-spin" />}
              {activa ? "Reemplazar certificado" : "Guardar certificado"}
            </Button>
          </div>
        </form>
      ) : (
        !activa && <p className="text-[13px] text-subtle">Primero generá el pedido en el paso 1.</p>
      )}
    </div>
  );
}

const NOMBRES_PASO: Record<ConnectionStep["key"], string> = {
  certificate: "Certificado",
  authentication: "Acceso a ARCA",
  invoicing: "Facturación electrónica",
};

function PasoPrueba({
  ambiente,
  prueba,
  habilitado,
  onResultado,
}: {
  ambiente: Environment;
  prueba: ConnectionTest | null;
  habilitado: boolean;
  onResultado: (r: ConnectionTest) => void;
}) {
  const [probando, setProbando] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function probar() {
    setProbando(true);
    setError(null);
    const r = await enviarJson<ConnectionTest>("authority/connection-test", "POST", { environment: ambiente });
    setProbando(false);
    if (r.ok) onResultado(r.datos);
    else setError(aArca(r.error.message));
  }

  return (
    <div className="flex flex-col gap-4">
      {prueba && (
        <ul className="divide-y divide-border rounded-md border border-border" aria-live="polite">
          {prueba.steps.map((paso) => (
            <li key={paso.key} className="flex gap-3 px-4 py-3">
              {paso.status === "ok" && <CircleCheck className="mt-0.5 h-4 w-4 shrink-0 text-good" aria-label="Correcto" />}
              {paso.status === "error" && <CircleX className="mt-0.5 h-4 w-4 shrink-0 text-critical" aria-label="Con error" />}
              {paso.status === "skipped" && <CircleMinus className="mt-0.5 h-4 w-4 shrink-0 text-subtle" aria-label="No se probó" />}
              <div className="min-w-0">
                <p className={cn("text-sm", paso.status === "skipped" && "text-subtle")}>{NOMBRES_PASO[paso.key]}</p>
                {paso.detail && <p className="mt-0.5 text-[13px] leading-relaxed text-muted">{aArca(paso.detail)}</p>}
                {paso.authority_code && <p className="mt-1 font-mono text-[11px] text-subtle">Código de ARCA: {paso.authority_code}</p>}
                {paso.status === "skipped" && <p className="mt-0.5 text-xs text-subtle">Se prueba cuando el paso anterior funcione.</p>}
              </div>
            </li>
          ))}
        </ul>
      )}
      {prueba && prueba.points_of_sale.length > 0 && (
        <div>
          <p className="text-[13px] text-muted">Puntos de venta en ARCA</p>
          <ul className="mt-2 flex flex-wrap gap-2">
            {prueba.points_of_sale.map((p) => (
              <li key={p.number}>
                <Badge tone={p.enabled ? "good" : "neutral"}>
                  <span className="font-mono">{String(p.number).padStart(5, "0")}</span>
                  {!p.enabled && <span className="text-subtle">{p.blocked ? " · bloqueado" : " · dado de baja"}</span>}
                </Badge>
              </li>
            ))}
          </ul>
        </div>
      )}
      {error && <Aviso tono="error">{error}</Aviso>}
      <div className="flex items-center justify-between gap-3">
        <p className="text-xs text-subtle">{habilitado ? "Tarda unos segundos." : "Primero subí el certificado."}</p>
        <Button type="button" className="shrink-0" variant={prueba?.ok ? "secondary" : "primary"} disabled={!habilitado || probando} onClick={probar}>
          {probando ? <Loader2 className="h-4 w-4 animate-spin" /> : <PlugZap className="h-4 w-4" />}
          {prueba ? "Probar de nuevo" : "Probar conexión"}
        </Button>
      </div>
    </div>
  );
}

function PasoPuntoVenta({
  ambiente,
  guardado,
  sugeridos,
  onGuardado,
}: {
  ambiente: Environment;
  guardado: number | null;
  sugeridos: number[];
  onGuardado: (punto: number | null) => void;
}) {
  const [valor, setValor] = useState(guardado === null ? "" : String(guardado));
  const [error, setError] = useState<string | null>(null);
  const [aviso, setAviso] = useState<string | null>(null);
  const [enviando, setEnviando] = useState(false);

  const numero = valor === "" ? null : Number(valor);
  const invalido = numero !== null && (!Number.isInteger(numero) || numero < 1 || numero > 99_999);
  const sinCambios = numero === guardado;

  async function guardar(evento: FormEvent) {
    evento.preventDefault();
    setEnviando(true);
    setError(null);
    setAviso(null);
    const r = await enviarJson<AuthoritySettings>(`authority/settings/${ambiente}`, "PUT", { default_point_of_sale: numero });
    setEnviando(false);
    if (!r.ok) {
      setError(r.error.message);
      return;
    }
    const nuevo = r.datos.default_point_of_sale[ambiente];
    onGuardado(nuevo);
    setAviso(nuevo === null ? "Quitamos el punto de venta por defecto." : `Listo: las facturas sin point_of_sale usan el ${nuevo}.`);
  }

  return (
    <form onSubmit={guardar} className="flex flex-col gap-3" noValidate>
      <div className="flex flex-col gap-3 sm:flex-row sm:items-end">
        <div className="sm:w-40">
          <Label htmlFor="punto-venta">Punto de venta</Label>
          <Input
            id="punto-venta"
            inputMode="numeric"
            placeholder="Ninguno"
            className="mt-2 font-mono"
            value={valor}
            aria-invalid={invalido}
            onChange={(e) => setValor(e.target.value.replace(/\D/g, "").slice(0, 5))}
          />
        </div>
        <Button type="submit" variant="secondary" disabled={invalido || sinCambios || enviando}>
          {enviando && <Loader2 className="h-4 w-4 animate-spin" />}
          Guardar
        </Button>
      </div>
      {invalido && <p className="text-xs text-critical">Tiene que estar entre 1 y 99999.</p>}
      {sugeridos.length > 0 && (
        <div className="flex flex-wrap items-center gap-2 text-xs text-subtle">
          Habilitados en ARCA:
          {sugeridos.map((s) => (
            <button
              key={s}
              type="button"
              onClick={() => setValor(String(s))}
              className="rounded border border-border px-2 py-0.5 font-mono text-foreground hover:border-border-strong"
            >
              {s}
            </button>
          ))}
        </div>
      )}
      {error && <Aviso tono="error">{error}</Aviso>}
      {aviso && <Aviso tono="ok">{aviso}</Aviso>}
      {guardado === null && !aviso && (
        <p className="flex items-center gap-1.5 text-xs text-subtle">
          <CircleDashed className="h-3.5 w-3.5" aria-hidden />
          Sin punto de venta por defecto, cada factura tiene que traer point_of_sale.
        </p>
      )}
    </form>
  );
}
