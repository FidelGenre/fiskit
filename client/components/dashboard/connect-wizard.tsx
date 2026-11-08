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
import { cn, isValidCuit, formatCuit, formatDate } from "@/lib/utils";

/** XX-XXXXXXXX-X while typing. */
function maskCuit(value: string) {
  const d = value.replace(/\D/g, "").slice(0, 11);
  if (d.length <= 2) return d;
  if (d.length <= 10) return `${d.slice(0, 2)}-${d.slice(2)}`;
  return `${d.slice(0, 2)}-${d.slice(2, 10)}-${d.slice(10)}`;
}

async function sendJson<T>(path: string, method: "POST" | "PUT", body: unknown): Promise<{ ok: true; data: T } | { ok: false; error: ApiError["error"] }> {
  try {
    const response = await fetch(`/api/internal/${path}`, {
      method: method,
      headers: { "content-type": "application/json" },
      body: JSON.stringify(body),
    });
    const data = await response.json();
    return response.ok ? { ok: true, data: data as T } : { ok: false, error: (data as ApiError).error };
  } catch {
    return { ok: false, error: { type: "api_error", code: "network", message: "No se pudo conectar con el servidor" } };
  }
}

/** The backend uses a neutral name for the agency; the dashboard shows its actual name. */
function withArcaName(message: string) {
  return message.replace(/La autoridad fiscal/g, "ARCA").replace(/la autoridad fiscal/g, "ARCA");
}

function download(name: string, content: string) {
  const url = URL.createObjectURL(new Blob([content], { type: "application/pkcs10" }));
  const link = document.createElement("a");
  link.href = url;
  link.download = name;
  link.click();
  URL.revokeObjectURL(url);
}

export function ConnectWizard({
  environment,
  companyName,
  settings,
  activeCredential: initialActive,
}: {
  environment: Environment;
  companyName: string;
  settings: AuthoritySettings;
  activeCredential: Credential | null;
}) {
  const [pendingRequest, setPendingRequest] = useState<PendingRequest | null>(
    settings.pending_requests.find((p) => p.environment === environment) ?? null,
  );
  const [csr, setCsr] = useState<CertificateRequest | null>(null);
  const [activeCredential, setActiveCredential] = useState<Credential | null>(initialActive);
  const [testResult, setTestResult] = useState<ConnectionTest | null>(null);
  const [savedPoint, setSavedPoint] = useState<number | null>(settings.default_point_of_sale[environment]);

  const alias = pendingRequest?.alias ?? "fiskit";
  const production = environment === "live";

  return (
    <div className="grid grid-cols-1 gap-6 lg:grid-cols-[minmax(0,1fr)_300px]">
      <ol className="flex min-w-0 flex-col gap-4">
        <Step
          number={1}
          title="Generá el pedido de certificado"
          done={Boolean(pendingRequest || activeCredential)}
          description="Creamos la clave privada en nuestro servidor, cifrada, y te damos el archivo .csr para ARCA. La clave nunca sale de acá."
        >
          <RequestStep
            environment={environment}
            initialCompanyName={companyName}
            initialCuit={pendingRequest?.cuit ?? activeCredential?.cuit ?? ""}
            pendingRequest={pendingRequest}
            csr={csr}
            onGenerated={(next, request) => {
              setPendingRequest(next);
              setCsr(request);
            }}
          />
        </Step>

        <Step
          number={2}
          title="Pedí el certificado en ARCA"
          done={Boolean(activeCredential)}
          description={
            production
              ? "Con tu CUIT y clave fiscal nivel 3, en arca.gob.ar."
              : "Con tu CUIT y clave fiscal, en arca.gob.ar. En homologación se usa WSASS, el autoservicio de certificados de prueba."
          }
        >
          <Instructions production={production} alias={alias} />
        </Step>

        <Step
          number={3}
          title="Subí el certificado"
          done={Boolean(activeCredential)}
          description="Solo el archivo que te dio ARCA. La clave ya la tenemos del paso 1."
        >
          <CertificateStep
            environment={environment}
            pendingRequest={pendingRequest}
            activeCredential={activeCredential}
            onUploaded={(credential) => {
              setActiveCredential(credential);
              setPendingRequest(null);
              setTestResult(null);
            }}
          />
        </Step>

        <Step
          number={4}
          title="Probá la conexión"
          done={testResult?.ok ?? false}
          description="Pedimos un permiso de acceso a ARCA con tu certificado y consultamos tus puntos de venta. No se emite ningún comprobante."
        >
          <TestStep environment={environment} testResult={testResult} onResult={setTestResult} enabled={Boolean(activeCredential)} />
        </Step>

        <Step
          number={5}
          title="Elegí el punto de venta por defecto"
          done={savedPoint !== null}
          description="Se usa cuando una factura llega a la API sin point_of_sale. Opcional."
        >
          <PointOfSaleStep
            environment={environment}
            saved={savedPoint}
            suggested={testResult?.points_of_sale.filter((p) => p.enabled).map((p) => p.number) ?? []}
            onSaved={setSavedPoint}
          />
        </Step>
      </ol>

      <aside className="flex h-fit flex-col gap-4 lg:sticky lg:top-6">
        <Card className="p-5">
          <p className="text-[13px] text-muted">Ambiente</p>
          <div className="mt-2">
            <Badge tone={production ? "good" : "warning"}>{production ? "Producción" : "Homologación"}</Badge>
          </div>
          <p className="mt-3 text-xs leading-relaxed text-subtle">
            {production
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

function Step({
  number,
  title,
  description,
  done,
  children,
}: {
  number: number;
  title: string;
  description: string;
  done: boolean;
  children: ReactNode;
}) {
  return (
    <li>
      <Card className="p-5 sm:p-6">
        <div className="flex items-start gap-3">
          <span
            className={cn(
              "flex h-7 w-7 shrink-0 items-center justify-center rounded-full border text-xs font-medium",
              done ? "border-good/40 bg-good/10" : "border-border text-muted",
            )}
            aria-hidden
          >
            {done ? <CircleCheck className="h-4 w-4 text-good" /> : number}
          </span>
          <div className="min-w-0 flex-1">
            <h2 className="text-sm font-medium">
              <span className="sr-only">Paso {number}{done ? ", completo" : ""}: </span>
              {title}
            </h2>
            <p className="mt-1 text-[13px] leading-relaxed text-muted">{description}</p>
            <div className="mt-4">{children}</div>
          </div>
        </div>
      </Card>
    </li>
  );
}

function Notice({ tone, children }: { tone: "error" | "ok"; children: ReactNode }) {
  return (
    <p
      role={tone === "error" ? "alert" : "status"}
      className={cn(
        "rounded-md border px-4 py-2.5 text-sm",
        tone === "error" ? "border-critical/40 bg-critical/10" : "border-good/30 bg-good/10",
      )}
    >
      {children}
    </p>
  );
}

function RequestStep({
  environment,
  initialCompanyName,
  initialCuit,
  pendingRequest,
  csr,
  onGenerated,
}: {
  environment: Environment;
  initialCompanyName: string;
  initialCuit: string;
  pendingRequest: PendingRequest | null;
  csr: CertificateRequest | null;
  onGenerated: (pendingRequest: PendingRequest, csr: CertificateRequest) => void;
}) {
  const [cuit, setCuit] = useState(maskCuit(initialCuit));
  const [companyName, setCompanyName] = useState(initialCompanyName);
  const [alias, setAlias] = useState(pendingRequest?.alias ?? "fiskit");
  const [error, setError] = useState<{ field?: string; message: string } | null>(null);
  const [sending, setSending] = useState(false);

  const cuitComplete = cuit.replace(/\D/g, "").length === 11;
  const invalidCuit = cuitComplete && !isValidCuit(cuit);
  const invalidAlias = alias.length > 0 && !/^[A-Za-z0-9]{1,30}$/.test(alias);
  const ready = cuitComplete && !invalidCuit && companyName.trim() && alias && !invalidAlias && !sending;

  async function generate(event: FormEvent) {
    event.preventDefault();
    setSending(true);
    setError(null);
    const r = await sendJson<CertificateRequest>("authority/certificate-requests", "POST", {
      environment: environment,
      cuit,
      company_name: companyName,
      alias,
    });
    setSending(false);
    if (!r.ok) {
      setError({ field: r.error.param, message: r.error.message });
      return;
    }
    download(r.data.filename, r.data.csr);
    const now = new Date();
    onGenerated(
      {
        environment: environment,
        cuit: cuit.replace(/\D/g, ""),
        alias,
        created_at: now.toISOString(),
        expires_at: new Date(now.getTime() + 30 * 86_400_000).toISOString(),
      },
      r.data,
    );
  }

  return (
    <form onSubmit={generate} className="flex flex-col gap-4" noValidate>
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
            aria-invalid={invalidCuit || error?.field === "cuit"}
            aria-describedby="pedido-cuit-ayuda"
            onChange={(e) => setCuit(maskCuit(e.target.value))}
          />
          <p id="pedido-cuit-ayuda" className={cn("mt-1.5 text-xs", invalidCuit || error?.field === "cuit" ? "text-critical" : "text-subtle")}>
            {error?.field === "cuit" ? error.message : invalidCuit ? "El dígito verificador no es válido" : "El que va a emitir las facturas."}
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
            aria-invalid={invalidAlias || error?.field === "alias"}
            aria-describedby="pedido-alias-ayuda"
            onChange={(e) => setAlias(e.target.value.trim())}
          />
          <p id="pedido-alias-ayuda" className={cn("mt-1.5 text-xs", invalidAlias || error?.field === "alias" ? "text-critical" : "text-subtle")}>
            {error?.field === "alias" ? error.message : "Solo letras y números. Usá el mismo en ARCA."}
          </p>
        </div>
      </div>
      <div>
        <Label htmlFor="pedido-razon">Razón social</Label>
        <Input
          id="pedido-razon"
          autoComplete="organization"
          className="mt-2"
          value={companyName}
          maxLength={100}
          aria-invalid={error?.field === "company_name"}
          onChange={(e) => setCompanyName(e.target.value)}
        />
        {error?.field === "company_name" && <p className="mt-1.5 text-xs text-critical">{error.message}</p>}
      </div>

      {error && !["cuit", "alias", "company_name"].includes(error.field ?? "") && <Notice tone="error">{error.message}</Notice>}

      {csr && (
        <div className="rounded-md border border-border bg-surface">
          <div className="flex items-center justify-between gap-2 border-b border-border px-3 py-1.5">
            <span className="truncate font-mono text-xs text-muted">{csr.filename}</span>
            <div className="flex items-center">
              <CopyButton value={csr.csr} label="Copiar el pedido" />
              <Button type="button" variant="ghost" size="icon" aria-label="Descargar de nuevo" title="Descargar de nuevo" onClick={() => download(csr.filename, csr.csr)}>
                <Download className="h-4 w-4" />
              </Button>
            </div>
          </div>
          <pre className="max-h-28 overflow-auto px-3 py-2 font-mono text-[11px] leading-relaxed text-subtle">{csr.csr}</pre>
        </div>
      )}
      {pendingRequest && !csr && (
        <p className="text-xs text-subtle">
          Ya generaste un pedido para {formatCuit(pendingRequest.cuit)} con el alias <span className="font-mono">{pendingRequest.alias}</span> el{" "}
          {formatDate(pendingRequest.created_at)}. Vale hasta el {formatDate(pendingRequest.expires_at)}. Si generás otro, el anterior deja de servir.
        </p>
      )}

      <div className="flex flex-col-reverse gap-3 sm:flex-row sm:items-center sm:justify-between">
        <p className="flex items-center gap-1.5 text-xs text-subtle">
          <LockKeyhole className="h-3.5 w-3.5 shrink-0" aria-hidden />
          RSA de 2048 bits, guardada con AES-256-GCM.
        </p>
        <Button type="submit" variant={pendingRequest ? "secondary" : "primary"} disabled={!ready}>
          {sending ? <Loader2 className="h-4 w-4 animate-spin" /> : <Download className="h-4 w-4" />}
          {pendingRequest ? "Generar otro pedido" : "Generar y descargar .csr"}
        </Button>
      </div>
    </form>
  );
}

function Instructions({ production, alias }: { production: boolean; alias: string }) {
  const Alias = <span className="rounded bg-surface-raised px-1 font-mono text-[12px] text-foreground">{alias}</span>;
  const steps: ReactNode[] = production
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
        {steps.map((step, i) => (
          <li key={i} className="flex gap-3 text-[13px] leading-relaxed text-muted">
            <span className="mt-px font-mono text-xs text-subtle" aria-hidden>
              {String.fromCharCode(97 + i)}.
            </span>
            <span className="min-w-0">{step}</span>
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

function CertificateStep({
  environment,
  pendingRequest,
  activeCredential,
  onUploaded,
}: {
  environment: Environment;
  pendingRequest: PendingRequest | null;
  activeCredential: Credential | null;
  onUploaded: (credential: Credential) => void;
}) {
  const [certificate, setCertificate] = useState<File | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [sending, setSending] = useState(false);

  async function upload(event: FormEvent) {
    event.preventDefault();
    if (!certificate || !pendingRequest) return;
    setSending(true);
    setError(null);
    const data = new FormData();
    data.set("environment", environment);
    data.set("cuit", pendingRequest.cuit);
    data.set("certificate", certificate);
    try {
      const response = await fetch("/api/internal/credentials", { method: "POST", body: data });
      const body = await response.json();
      if (!response.ok) {
        setError(withArcaName((body as ApiError).error.message));
        return;
      }
      setCertificate(null);
      onUploaded(body as Credential);
    } catch {
      setError("No se pudo conectar con el servidor");
    } finally {
      setSending(false);
    }
  }

  return (
    <div className="flex flex-col gap-4">
      {activeCredential && (
        <Notice tone="ok">
          Certificado activo de {formatCuit(activeCredential.cuit)}. Vence el {formatDate(activeCredential.valid_until)}.
        </Notice>
      )}
      {pendingRequest ? (
        <form onSubmit={upload} className="flex flex-col gap-4" noValidate>
          <Dropzone
            label={`Certificado de ${formatCuit(pendingRequest.cuit)}`}
            help=".crt, .pem o .cer · máx. 64 KB"
            extensions={[".crt", ".pem", ".cer"]}
            file={certificate}
            error={error}
            onFileChange={(file, e) => {
              setCertificate(file);
              setError(e);
            }}
          />
          <div className="flex justify-end">
            <Button type="submit" disabled={!certificate || sending}>
              {sending && <Loader2 className="h-4 w-4 animate-spin" />}
              {activeCredential ? "Reemplazar certificado" : "Guardar certificado"}
            </Button>
          </div>
        </form>
      ) : (
        !activeCredential && <p className="text-[13px] text-subtle">Primero generá el pedido en el paso 1.</p>
      )}
    </div>
  );
}

const STEP_NAMES: Record<ConnectionStep["key"], string> = {
  certificate: "Certificado",
  authentication: "Acceso a ARCA",
  invoicing: "Facturación electrónica",
};

function TestStep({
  environment,
  testResult,
  enabled,
  onResult,
}: {
  environment: Environment;
  testResult: ConnectionTest | null;
  enabled: boolean;
  onResult: (r: ConnectionTest) => void;
}) {
  const [testing, setTesting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function runTest() {
    setTesting(true);
    setError(null);
    const r = await sendJson<ConnectionTest>("authority/connection-test", "POST", { environment: environment });
    setTesting(false);
    if (r.ok) onResult(r.data);
    else setError(withArcaName(r.error.message));
  }

  return (
    <div className="flex flex-col gap-4">
      {testResult && (
        <ul className="divide-y divide-border rounded-md border border-border" aria-live="polite">
          {testResult.steps.map((step) => (
            <li key={step.key} className="flex gap-3 px-4 py-3">
              {step.status === "ok" && <CircleCheck className="mt-0.5 h-4 w-4 shrink-0 text-good" aria-label="Correcto" />}
              {step.status === "error" && <CircleX className="mt-0.5 h-4 w-4 shrink-0 text-critical" aria-label="Con error" />}
              {step.status === "skipped" && <CircleMinus className="mt-0.5 h-4 w-4 shrink-0 text-subtle" aria-label="No se probó" />}
              <div className="min-w-0">
                <p className={cn("text-sm", step.status === "skipped" && "text-subtle")}>{STEP_NAMES[step.key]}</p>
                {step.detail && <p className="mt-0.5 text-[13px] leading-relaxed text-muted">{withArcaName(step.detail)}</p>}
                {step.authority_code && <p className="mt-1 font-mono text-[11px] text-subtle">Código de ARCA: {step.authority_code}</p>}
                {step.status === "skipped" && <p className="mt-0.5 text-xs text-subtle">Se prueba cuando el paso anterior funcione.</p>}
              </div>
            </li>
          ))}
        </ul>
      )}
      {testResult && testResult.points_of_sale.length > 0 && (
        <div>
          <p className="text-[13px] text-muted">Puntos de venta en ARCA</p>
          <ul className="mt-2 flex flex-wrap gap-2">
            {testResult.points_of_sale.map((p) => (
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
      {error && <Notice tone="error">{error}</Notice>}
      <div className="flex items-center justify-between gap-3">
        <p className="text-xs text-subtle">{enabled ? "Tarda unos segundos." : "Primero subí el certificado."}</p>
        <Button type="button" className="shrink-0" variant={testResult?.ok ? "secondary" : "primary"} disabled={!enabled || testing} onClick={runTest}>
          {testing ? <Loader2 className="h-4 w-4 animate-spin" /> : <PlugZap className="h-4 w-4" />}
          {testResult ? "Probar de nuevo" : "Probar conexión"}
        </Button>
      </div>
    </div>
  );
}

function PointOfSaleStep({
  environment,
  saved,
  suggested,
  onSaved,
}: {
  environment: Environment;
  saved: number | null;
  suggested: number[];
  onSaved: (point: number | null) => void;
}) {
  const [value, setValue] = useState(saved === null ? "" : String(saved));
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [sending, setSending] = useState(false);

  const number = value === "" ? null : Number(value);
  const invalid = number !== null && (!Number.isInteger(number) || number < 1 || number > 99_999);
  const unchanged = number === saved;

  async function save(event: FormEvent) {
    event.preventDefault();
    setSending(true);
    setError(null);
    setNotice(null);
    const r = await sendJson<AuthoritySettings>(`authority/settings/${environment}`, "PUT", { default_point_of_sale: number });
    setSending(false);
    if (!r.ok) {
      setError(r.error.message);
      return;
    }
    const next = r.data.default_point_of_sale[environment];
    onSaved(next);
    setNotice(next === null ? "Quitamos el punto de venta por defecto." : `Listo: las facturas sin point_of_sale usan el ${next}.`);
  }

  return (
    <form onSubmit={save} className="flex flex-col gap-3" noValidate>
      <div className="flex flex-col gap-3 sm:flex-row sm:items-end">
        <div className="sm:w-40">
          <Label htmlFor="punto-venta">Punto de venta</Label>
          <Input
            id="punto-venta"
            inputMode="numeric"
            placeholder="Ninguno"
            className="mt-2 font-mono"
            value={value}
            aria-invalid={invalid}
            onChange={(e) => setValue(e.target.value.replace(/\D/g, "").slice(0, 5))}
          />
        </div>
        <Button type="submit" variant="secondary" disabled={invalid || unchanged || sending}>
          {sending && <Loader2 className="h-4 w-4 animate-spin" />}
          Guardar
        </Button>
      </div>
      {invalid && <p className="text-xs text-critical">Tiene que estar entre 1 y 99999.</p>}
      {suggested.length > 0 && (
        <div className="flex flex-wrap items-center gap-2 text-xs text-subtle">
          Habilitados en ARCA:
          {suggested.map((s) => (
            <button
              key={s}
              type="button"
              onClick={() => setValue(String(s))}
              className="rounded border border-border px-2 py-0.5 font-mono text-foreground hover:border-border-strong"
            >
              {s}
            </button>
          ))}
        </div>
      )}
      {error && <Notice tone="error">{error}</Notice>}
      {notice && <Notice tone="ok">{notice}</Notice>}
      {saved === null && !notice && (
        <p className="flex items-center gap-1.5 text-xs text-subtle">
          <CircleDashed className="h-3.5 w-3.5" aria-hidden />
          Sin punto de venta por defecto, cada factura tiene que traer point_of_sale.
        </p>
      )}
    </form>
  );
}
