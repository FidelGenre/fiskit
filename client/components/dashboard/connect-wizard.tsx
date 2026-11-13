"use client";

import { useState, type FormEvent, type ReactNode } from "react";
import Link from "next/link";
import {
  CircleCheck,
  CircleDashed,
  CircleMinus,
  CircleX,
  Download,
  ArrowRight,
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
import { useMessages } from "@/components/i18n/i18n-provider";
import type { Messages } from "@/lib/i18n/messages";

/**
 * Connecting without a certificate (delegation) is open as a beta, second to the certificate, until a real
 * client tries it. The connection test at the end tells the person right away if ARCA did not accept it, and
 * offers the certificate instead, so a failed delegation is never left half connected.
 */
const DELEGATION_READY = true;

/** XX-XXXXXXXX-X while typing. */
function maskCuit(value: string) {
  const d = value.replace(/\D/g, "").slice(0, 11);
  if (d.length <= 2) return d;
  if (d.length <= 10) return `${d.slice(0, 2)}-${d.slice(2)}`;
  return `${d.slice(0, 2)}-${d.slice(2, 10)}-${d.slice(10)}`;
}

async function sendJson<T>(t: Messages, path: string, method: "POST" | "PUT", body: unknown): Promise<{ ok: true; data: T } | { ok: false; error: ApiError["error"] }> {
  try {
    const response = await fetch(`/api/internal/${path}`, {
      method: method,
      headers: { "content-type": "application/json" },
      body: JSON.stringify(body),
    });
    const data = await response.json();
    return response.ok ? { ok: true, data: data as T } : { ok: false, error: (data as ApiError).error };
  } catch {
    return { ok: false, error: { type: "api_error", code: "network", message: t.common.serverUnreachableShort } };
  }
}

/** The backend uses a neutral name for the agency, in English or Spanish; the dashboard shows its actual name. */
function withArcaName(message: string) {
  return message.replace(/[Tt]he tax authority|[Ll]a autoridad fiscal/g, "ARCA");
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
  const [credential, setCredential] = useState<Credential | null>(initialActive);
  const [testResult, setTestResult] = useState<ConnectionTest | null>(null);
  const [savedPoint, setSavedPoint] = useState<number | null>(settings.default_point_of_sale[environment]);
  const { t } = useMessages();
  const steps = t.connect.steps;

  const alias = pendingRequest?.alias ?? "fiskit";
  const production = environment === "live";
  const delegateCuit = production && DELEGATION_READY ? settings.delegate_cuit : null;
  // Own certificate by default; whoever already connected without one sees that path
  const [mode, setMode] = useState<"delegation" | "certificate">(
    delegateCuit && initialActive?.delegated ? "delegation" : "certificate",
  );
  const activeCredential = credential?.delegated ? null : credential;
  const setActiveCredential = setCredential;

  const testAndPointOfSale = (
    <>
      <TestStep environment={environment} testResult={testResult} onResult={setTestResult} enabled={Boolean(credential)} />
      <div className="mt-6 border-t border-border pt-5">
        <PointOfSaleStep
          environment={environment}
          saved={savedPoint}
          suggested={testResult?.points_of_sale.filter((p) => p.enabled).map((p) => p.number) ?? []}
          onSaved={setSavedPoint}
        />
      </div>
    </>
  );

  return (
    <div className="grid grid-cols-1 gap-6 lg:grid-cols-[minmax(0,1fr)_300px]">
      <div className="flex min-w-0 flex-col gap-4">
      {production && (
        <div role="radiogroup" aria-label={t.connect.mode.label} className="grid gap-3 sm:grid-cols-2">
          {(["certificate", "delegation"] as const).map((option) => {
            const soon = option === "delegation" && !delegateCuit;
            return (
            <button
              key={option}
              type="button"
              role="radio"
              aria-checked={mode === option}
              disabled={soon}
              onClick={() => {
                setMode(option);
                setTestResult(null);
              }}
              className={cn(
                "rounded-xl border p-4 text-left transition-colors",
                mode === option ? "border-accent/60 bg-accent/5" : "border-border hover:border-foreground/30",
                soon && "cursor-not-allowed opacity-55 hover:border-border",
              )}
            >
              <span className="flex items-center gap-2 text-sm font-medium">
                {t.connect.mode[option].title}
                {option === "delegation" &&
                  (settings.platform ? <Badge>{t.connect.mode.platformBadge}</Badge> : soon ? <Badge>{t.connect.mode.comingSoon}</Badge> : <Badge tone="accent">{t.connect.mode.beta}</Badge>)}
              </span>
              <span className="mt-1 block text-[13px] leading-relaxed text-muted">{option === "delegation" && settings.platform ? t.connect.mode.platformHelp : t.connect.mode[option].description}</span>
            </button>
            );
          })}
        </div>
      )}
      {delegateCuit && mode === "delegation" ? (
        <ol className="flex min-w-0 flex-col gap-4">
          <Step
            number={1}
            title={t.connect.delegation.cuitStep.title}
            done={Boolean(credential?.delegated)}
            description={t.connect.delegation.cuitStep.description}
          >
            <DelegationCuitStep
              initialCuit={credential?.cuit ?? pendingRequest?.cuit ?? ""}
              delegateCuit={delegateCuit}
              saved={credential?.delegated ? credential : null}
              onSaved={(next) => {
                setCredential(next);
                setTestResult(null);
              }}
            />
          </Step>
          <Step
            number={2}
            title={t.connect.delegation.authorizeStep.title}
            done={testResult?.ok ?? false}
            description={t.connect.delegation.authorizeStep.description}
          >
            <div className="mb-3 flex items-center gap-2 rounded-md border border-border bg-surface px-3 py-2">
              <span className="text-[13px] text-muted">{t.connect.delegation.cuitToAuthorize}</span>
              <span className="font-mono text-sm text-foreground">{formatCuit(delegateCuit)}</span>
              <CopyButton value={delegateCuit} label={t.connect.delegation.copyCuit} />
            </div>
            <Instructions steps={t.connect.delegation.instructions} alias={formatCuit(delegateCuit)} />
          </Step>
          <Step
            number={3}
            title={t.connect.delegation.pointOfSaleStep.title}
            done={testResult?.ok ?? false}
            description={t.connect.delegation.pointOfSaleStep.description}
          >
            <Instructions steps={[t.connect.instructions.enableLive[1]]} alias="" />
          </Step>
          <Step number={4} title={steps.test.title} done={testResult?.ok ?? false} description={steps.test.description}>
            {testAndPointOfSale}
          </Step>
          {testResult && !testResult.ok && (
            <div className="rounded-xl border border-border bg-surface p-4">
              <p className="text-sm font-medium">{t.connect.mode.fallback.title}</p>
              <p className="mt-1 text-[13px] leading-relaxed text-muted">{t.connect.mode.fallback.text}</p>
              <button
                type="button"
                onClick={() => {
                  setMode("certificate");
                  setTestResult(null);
                  window.scrollTo({ top: 0, behavior: "smooth" });
                }}
                className="mt-3 inline-flex h-8 items-center rounded-md border border-border px-3 text-[13px] font-medium text-foreground transition-colors hover:border-border-strong"
              >
                {t.connect.mode.fallback.button}
              </button>
            </div>
          )}
        </ol>
      ) : (
      <ol className="flex min-w-0 flex-col gap-4">
        <Step
          number={1}
          title={steps.request.title}
          done={Boolean(pendingRequest || activeCredential)}
          description={steps.request.description}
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
          title={steps.arca.title}
          done={Boolean(activeCredential)}
          description={production ? steps.arca.descriptionLive : steps.arca.descriptionTest}
        >
          <Instructions
            steps={production ? t.connect.instructions.certificateLive : t.connect.instructions.certificateTest}
            alias={alias}
          />
        </Step>

        <Step
          number={3}
          title={steps.upload.title}
          done={Boolean(activeCredential)}
          description={steps.upload.description}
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
          title={steps.enable.title}
          done={testResult?.ok ?? false}
          description={production ? steps.enable.descriptionLive : steps.enable.descriptionTest}
        >
          <Instructions
            steps={production ? t.connect.instructions.enableLive : t.connect.instructions.enableTest}
            alias={alias}
          />
        </Step>

        <Step
          number={5}
          title={steps.test.title}
          done={testResult?.ok ?? false}
          description={steps.test.description}
        >
          {testAndPointOfSale}
        </Step>
      </ol>
      )}
      </div>

      <aside className="flex h-fit flex-col gap-4 lg:sticky lg:top-6">
        <Card className="p-5">
          <p className="text-[13px] text-muted">{t.common.environment}</p>
          <div className="mt-2">
            <Badge tone={production ? "good" : "warning"}>{production ? t.common.production : t.common.testing}</Badge>
          </div>
          <p className="mt-3 text-xs leading-relaxed text-subtle">
            {!production ? t.connect.environmentTest : mode === "delegation" && delegateCuit ? t.connect.environmentLiveDelegated : t.connect.environmentLive}
          </p>
        </Card>
        {!(mode === "delegation" && delegateCuit) && (
        <Card className="p-5">
          <p className="text-[13px] text-muted">{t.connect.haveCertificate}</p>
          <p className="mt-2 text-xs leading-relaxed text-subtle">
            {t.connect.haveCertificateHelp}
          </p>
          <Link href="#own-certificate" className="mt-3 inline-flex text-[13px] text-foreground underline-offset-4 hover:underline">
            {t.connect.uploadBoth}
          </Link>
        </Card>
        )}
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
  const { t } = useMessages();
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
              <span className="sr-only">{t.connect.stepLabel(number, done)}</span>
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

/** The CUIT that will invoice through the platform's certificate, once it authorizes the platform in ARCA. */
function DelegationCuitStep({
  initialCuit,
  delegateCuit,
  saved,
  onSaved,
}: {
  initialCuit: string;
  delegateCuit: string;
  saved: Credential | null;
  onSaved: (credential: Credential) => void;
}) {
  const [cuit, setCuit] = useState(maskCuit(initialCuit));
  const [error, setError] = useState<string | null>(null);
  const [sending, setSending] = useState(false);
  const { t } = useMessages();

  const digits = cuit.replace(/\D/g, "");
  const invalid = digits.length === 11 && !isValidCuit(cuit);
  const unchanged = saved !== null && saved.cuit === digits;
  const ready = digits.length === 11 && !invalid && !unchanged && !sending;

  async function save(event: FormEvent) {
    event.preventDefault();
    setSending(true);
    setError(null);
    const r = await sendJson<Credential>(t, "authority/delegation", "POST", { environment: "live", cuit });
    setSending(false);
    if (!r.ok) {
      setError(r.error.message);
      return;
    }
    onSaved(r.data);
  }

  return (
    <form onSubmit={save} className="flex flex-col gap-3" noValidate>
      <div className="flex flex-col gap-3 sm:flex-row sm:items-end">
        <div className="sm:w-56">
          <Label htmlFor="delegation-cuit">{t.connect.request.cuit}</Label>
          <Input
            id="delegation-cuit"
            inputMode="numeric"
            placeholder="20-12345678-9"
            className="mt-2 font-mono"
            value={cuit}
            aria-invalid={invalid || Boolean(error)}
            onChange={(e) => setCuit(maskCuit(e.target.value))}
          />
        </div>
        <Button type="submit" disabled={!ready}>
          {sending ? <Loader2 className="h-4 w-4 animate-spin" aria-hidden /> : null}
          {t.connect.delegation.save}
        </Button>
      </div>
      {invalid && <p className="text-xs text-critical">{t.common.invalidCheckDigit}</p>}
      {error && <Notice tone="error">{error}</Notice>}
      {saved && !error && (
        <Notice tone="ok">{t.connect.delegation.saved(formatCuit(saved.cuit), formatCuit(delegateCuit))}</Notice>
      )}
    </form>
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
  const { locale, t } = useMessages();

  const cuitComplete = cuit.replace(/\D/g, "").length === 11;
  const invalidCuit = cuitComplete && !isValidCuit(cuit);
  const invalidAlias = alias.length > 0 && !/^[A-Za-z0-9]{1,30}$/.test(alias);
  const ready = cuitComplete && !invalidCuit && companyName.trim() && alias && !invalidAlias && !sending;

  async function generate(event: FormEvent) {
    event.preventDefault();
    setSending(true);
    setError(null);
    const r = await sendJson<CertificateRequest>(t, "authority/certificate-requests", "POST", {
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
          <Label htmlFor="request-cuit">{t.connect.request.cuit}</Label>
          <Input
            id="request-cuit"
            inputMode="numeric"
            autoComplete="off"
            placeholder="20-12345678-9"
            className="mt-2 font-mono"
            value={cuit}
            aria-invalid={invalidCuit || error?.field === "cuit"}
            aria-describedby="request-cuit-help"
            onChange={(e) => setCuit(maskCuit(e.target.value))}
          />
          <p id="request-cuit-help" className={cn("mt-1.5 text-xs", invalidCuit || error?.field === "cuit" ? "text-critical" : "text-subtle")}>
            {error?.field === "cuit" ? error.message : invalidCuit ? t.common.invalidCheckDigit : t.connect.request.cuitHelp}
          </p>
        </div>
        <div>
          <Label htmlFor="request-alias">{t.connect.request.alias}</Label>
          <Input
            id="request-alias"
            autoComplete="off"
            className="mt-2 font-mono"
            value={alias}
            maxLength={30}
            aria-invalid={invalidAlias || error?.field === "alias"}
            aria-describedby="request-alias-help"
            onChange={(e) => setAlias(e.target.value.trim())}
          />
          <p id="request-alias-help" className={cn("mt-1.5 text-xs", invalidAlias || error?.field === "alias" ? "text-critical" : "text-subtle")}>
            {error?.field === "alias" ? error.message : t.connect.request.aliasHelp}
          </p>
        </div>
      </div>
      <div>
        <Label htmlFor="request-company">{t.connect.request.companyName}</Label>
        <Input
          id="request-company"
          autoComplete="organization"
          className="mt-2"
          value={companyName}
          maxLength={100}
          aria-invalid={error?.field === "company_name"}
          aria-describedby="request-company-help"
          onChange={(e) => setCompanyName(e.target.value)}
        />
        <p id="request-company-help" className={cn("mt-1.5 text-xs", error?.field === "company_name" ? "text-critical" : "text-subtle")}>
          {error?.field === "company_name" ? error.message : t.connect.request.companyNameHelp}
        </p>
      </div>

      {error && !["cuit", "alias", "company_name"].includes(error.field ?? "") && <Notice tone="error">{error.message}</Notice>}

      {csr && (
        <div className="rounded-md border border-border bg-surface">
          <div className="flex items-center justify-between gap-2 border-b border-border px-3 py-1.5">
            <span className="truncate font-mono text-xs text-muted">{csr.filename}</span>
            <div className="flex items-center">
              <CopyButton value={csr.csr} label={t.connect.request.copy} />
              <Button type="button" variant="ghost" size="icon" aria-label={t.connect.request.downloadAgain} title={t.connect.request.downloadAgain} onClick={() => download(csr.filename, csr.csr)}>
                <Download className="h-4 w-4" />
              </Button>
            </div>
          </div>
          <pre className="max-h-28 overflow-auto px-3 py-2 font-mono text-[11px] leading-relaxed text-subtle">{csr.csr}</pre>
        </div>
      )}
      {pendingRequest && !csr && (
        <p className="text-xs text-subtle">
          {t.connect.request.existing(
            formatCuit(pendingRequest.cuit),
            pendingRequest.alias,
            formatDate(pendingRequest.created_at, locale),
            formatDate(pendingRequest.expires_at, locale),
          )}
        </p>
      )}

      <div className="flex flex-col-reverse gap-3 sm:flex-row sm:items-center sm:justify-between">
        <p className="flex items-center gap-1.5 text-xs text-subtle">
          <LockKeyhole className="h-3.5 w-3.5 shrink-0" aria-hidden />
          {t.connect.request.keyInfo}
        </p>
        <Button type="submit" variant={pendingRequest ? "secondary" : "primary"} disabled={!ready}>
          {sending ? <Loader2 className="h-4 w-4 animate-spin" /> : <Download className="h-4 w-4" />}
          {pendingRequest ? t.connect.request.generateAnother : t.connect.request.generate}
        </Button>
      </div>
    </form>
  );
}

/**
 * Renders one instruction line: {text} is a menu or service name in ARCA (bold), [alias] is the
 * certificate alias and `text` is code.
 */
function Rich({ text, alias }: { text: string; alias: ReactNode }) {
  return (
    <>
      {text.split(/(\{[^}]+\}|\[alias\]|`[^`]+`)/).map((part, i) => {
        if (part === "[alias]") return <span key={i}>{alias}</span>;
        if (part.startsWith("{")) return <strong key={i} className="font-medium text-foreground">{part.slice(1, -1)}</strong>;
        if (part.startsWith("`")) return <span key={i} className="font-mono text-[12px]">{part.slice(1, -1)}</span>;
        return part;
      })}
    </>
  );
}

function Instructions({ steps, alias }: { steps: string[]; alias: string }) {
  const { t } = useMessages();
  const Alias = <span className="rounded bg-surface-raised px-1 font-mono text-[12px] text-foreground">{alias}</span>;
  return (
    <div>
      <ol className="flex flex-col gap-2.5">
        {steps.map((step, i) => (
          <li key={i} className="flex gap-3 text-[13px] leading-relaxed text-muted">
            <span className="mt-px font-mono text-xs text-subtle" aria-hidden>
              {String.fromCharCode(97 + i)}.
            </span>
            <span className="min-w-0">
              <Rich text={step} alias={Alias} />
            </span>
          </li>
        ))}
      </ol>
      <div className="mt-4 flex flex-wrap gap-x-5 gap-y-2">
        <a
          href="https://auth.afip.gob.ar/contribuyente_/login.xhtml"
          target="_blank"
          rel="noreferrer"
          className="inline-flex items-center gap-1.5 text-[13px] text-foreground underline-offset-4 hover:underline"
        >
          {t.connect.instructions.goToArca}
          <ExternalLink className="h-3.5 w-3.5" aria-hidden />
        </a>
        <Link
          href="/guide"
          target="_blank"
          className="inline-flex items-center gap-1.5 text-[13px] text-foreground underline-offset-4 hover:underline"
        >
          {t.connect.instructions.fullGuide}
          <ExternalLink className="h-3.5 w-3.5" aria-hidden />
        </Link>
      </div>
      <p className="mt-2 text-xs text-subtle">{t.connect.instructions.menusMayVary}</p>
    </div>
  );
}

/** Catches the usual mistakes before sending: the request instead of the certificate, or random text. */
export function certificateTextProblem(text: string, t: Messages): string | null {
  if (text.includes("BEGIN CERTIFICATE REQUEST") || text.includes("BEGIN NEW CERTIFICATE REQUEST")) {
    return t.connect.upload.isRequest;
  }
  if (!text.includes("-----BEGIN CERTIFICATE-----")) {
    return t.connect.upload.notACertificate;
  }
  return null;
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
  // In testing ARCA shows the certificate as text (WSASS); in production it is a file download
  const [mode, setMode] = useState<"paste" | "file">(environment === "test" ? "paste" : "file");
  const [certificate, setCertificate] = useState<File | null>(null);
  const [pasted, setPasted] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [sending, setSending] = useState(false);
  const { locale, t } = useMessages();
  const ready = mode === "paste" ? pasted.trim() !== "" : certificate !== null;

  async function upload(event: FormEvent) {
    event.preventDefault();
    if (!ready || !pendingRequest) return;
    let file = certificate;
    if (mode === "paste") {
      const problem = certificateTextProblem(pasted, t);
      if (problem) {
        setError(problem);
        return;
      }
      file = new File([pasted.trim() + "\n"], "certificate.crt", { type: "application/x-x509-ca-cert" });
    } else if (file) {
      const problem = certificateTextProblem(await file.text(), t);
      if (problem) {
        setError(problem);
        return;
      }
    }
    if (!file) return;
    setSending(true);
    setError(null);
    const data = new FormData();
    data.set("environment", environment);
    data.set("cuit", pendingRequest.cuit);
    data.set("certificate", file);
    try {
      const response = await fetch("/api/internal/credentials", { method: "POST", body: data });
      const body = await response.json();
      if (!response.ok) {
        setError(withArcaName((body as ApiError).error.message));
        return;
      }
      setCertificate(null);
      setPasted("");
      onUploaded(body as Credential);
    } catch {
      setError(t.common.serverUnreachableShort);
    } finally {
      setSending(false);
    }
  }

  return (
    <div className="flex flex-col gap-4">
      {activeCredential && (
        <Notice tone="ok">
          {t.connect.upload.active(formatCuit(activeCredential.cuit), formatDate(activeCredential.valid_until, locale))}
        </Notice>
      )}
      {pendingRequest ? (
        <form onSubmit={upload} className="flex flex-col gap-4" noValidate>
          <div
            role="radiogroup"
            aria-label={t.connect.upload.modeLabel}
            className="flex h-8 w-fit items-center rounded-md border border-border bg-surface p-0.5"
          >
            {(["paste", "file"] as const).map((option) => (
              <button
                key={option}
                type="button"
                role="radio"
                aria-checked={mode === option}
                onClick={() => {
                  setMode(option);
                  setError(null);
                }}
                className={cn(
                  "flex h-full items-center rounded-[5px] px-3 text-xs font-medium transition-colors",
                  mode === option
                    ? "bg-surface-raised text-foreground shadow-[0_0_0_1px_var(--border-strong)]"
                    : "text-muted hover:text-foreground",
                )}
              >
                {option === "paste" ? t.connect.upload.pasteMode : t.connect.upload.fileMode}
              </button>
            ))}
          </div>
          {mode === "paste" ? (
            <div>
              <Label htmlFor="certificate-text" className="mb-2">
                {t.connect.upload.pasteLabel(formatCuit(pendingRequest.cuit))}
              </Label>
              <textarea
                id="certificate-text"
                value={pasted}
                onChange={(e) => {
                  setPasted(e.target.value);
                  setError(null);
                }}
                rows={8}
                spellCheck={false}
                autoComplete="off"
                placeholder={t.connect.upload.pastePlaceholder}
                aria-invalid={error ? true : undefined}
                aria-describedby="certificate-text-help"
                className={cn(
                  "w-full resize-y rounded-md border border-border bg-background px-3 py-2 font-mono text-xs leading-relaxed text-foreground placeholder:text-subtle",
                  "transition-colors hover:border-border-strong focus-visible:border-accent/70 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent/25",
                  "aria-[invalid=true]:border-critical/70",
                )}
              />
              {error ? (
                <p className="mt-1.5 text-xs text-critical" role="alert">{error}</p>
              ) : (
                <p id="certificate-text-help" className="mt-1.5 text-xs text-subtle">{t.connect.upload.pasteHelp}</p>
              )}
            </div>
          ) : (
            <Dropzone
              label={t.connect.upload.label(formatCuit(pendingRequest.cuit))}
              help={t.credentials.certificateHelp}
              extensions={[".crt", ".pem", ".cer"]}
              file={certificate}
              error={error}
              onFileChange={(file, e) => {
                setCertificate(file);
                setError(e);
              }}
            />
          )}
          <div className="flex justify-end">
            <Button type="submit" disabled={!ready || sending}>
              {sending && <Loader2 className="h-4 w-4 animate-spin" />}
              {activeCredential ? t.connect.upload.replace : t.connect.upload.save}
            </Button>
          </div>
        </form>
      ) : (
        !activeCredential && <p className="text-[13px] text-subtle">{t.connect.upload.firstGenerate}</p>
      )}
    </div>
  );
}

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
  const { t } = useMessages();
  const names: Record<ConnectionStep["key"], string> = t.connect.test.names;

  async function runTest() {
    setTesting(true);
    setError(null);
    const r = await sendJson<ConnectionTest>(t, "authority/connection-test", "POST", { environment: environment });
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
              {step.status === "ok" && <CircleCheck className="mt-0.5 h-4 w-4 shrink-0 text-good" aria-label={t.connect.test.ok} />}
              {step.status === "error" && <CircleX className="mt-0.5 h-4 w-4 shrink-0 text-critical" aria-label={t.connect.test.error} />}
              {step.status === "skipped" && <CircleMinus className="mt-0.5 h-4 w-4 shrink-0 text-subtle" aria-label={t.connect.test.skipped} />}
              <div className="min-w-0">
                <p className={cn("text-sm", step.status === "skipped" && "text-subtle")}>{names[step.key]}</p>
                {step.detail && <p className="mt-0.5 text-[13px] leading-relaxed text-muted">{withArcaName(step.detail)}</p>}
                {step.authority_code && <p className="mt-1 font-mono text-[11px] text-subtle">{t.connect.test.arcaCode(step.authority_code)}</p>}
                {step.status === "skipped" && <p className="mt-0.5 text-xs text-subtle">{t.connect.test.skippedHelp}</p>}
              </div>
            </li>
          ))}
        </ul>
      )}
      {testResult && testResult.points_of_sale.length > 0 && (
        <div>
          <p className="text-[13px] text-muted">{t.connect.test.pointsOfSale}</p>
          <ul className="mt-2 flex flex-wrap gap-2">
            {testResult.points_of_sale.map((p) => (
              <li key={p.number}>
                <Badge tone={p.enabled ? "good" : "neutral"}>
                  <span className="font-mono">{String(p.number).padStart(5, "0")}</span>
                  {!p.enabled && <span className="text-subtle">{p.blocked ? t.connect.test.blocked : t.connect.test.dropped}</span>}
                </Badge>
              </li>
            ))}
          </ul>
        </div>
      )}
      {error && <Notice tone="error">{error}</Notice>}
      {testResult?.ok && (
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-md border border-good/40 bg-good/10 px-4 py-3">
          <p className="text-[13px] text-foreground">{t.connect.test.next}</p>
          <Link href="/dashboard/company" className="inline-flex shrink-0 items-center gap-1 text-[13px] font-medium text-foreground underline-offset-4 hover:underline">
            {t.connect.test.goToCompany}
            <ArrowRight className="h-3.5 w-3.5" aria-hidden />
          </Link>
        </div>
      )}
      <div className="flex items-center justify-between gap-3">
        <p className="text-xs text-subtle">{enabled ? t.connect.test.takesSeconds : t.connect.test.uploadFirst}</p>
        <Button type="button" className="shrink-0" variant={testResult?.ok ? "secondary" : "primary"} disabled={!enabled || testing} onClick={runTest}>
          {testing ? <Loader2 className="h-4 w-4 animate-spin" /> : <PlugZap className="h-4 w-4" />}
          {testResult ? t.connect.test.again : t.connect.test.run}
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
  const { t } = useMessages();

  const number = value === "" ? null : Number(value);
  const invalid = number !== null && (!Number.isInteger(number) || number < 1 || number > 99_999);
  const unchanged = number === saved;

  async function save(event: FormEvent) {
    event.preventDefault();
    setSending(true);
    setError(null);
    setNotice(null);
    const r = await sendJson<AuthoritySettings>(t, `authority/settings/${environment}`, "PUT", { default_point_of_sale: number });
    setSending(false);
    if (!r.ok) {
      setError(r.error.message);
      return;
    }
    const next = r.data.default_point_of_sale[environment];
    onSaved(next);
    setNotice(next === null ? t.connect.pointOfSale.cleared : t.connect.pointOfSale.savedNotice(next));
  }

  return (
    <form onSubmit={save} className="flex flex-col gap-3" noValidate>
      <div>
        <h3 className="text-[13px] font-medium">{t.connect.pointOfSale.title}</h3>
        <p className="mt-1 text-[13px] leading-relaxed text-muted">{t.connect.pointOfSale.description}</p>
      </div>
      <div className="flex flex-col gap-3 sm:flex-row sm:items-end">
        <div className="sm:w-40">
          <Label htmlFor="point-of-sale">{t.connect.pointOfSale.label}</Label>
          <Input
            id="point-of-sale"
            inputMode="numeric"
            placeholder={t.connect.pointOfSale.placeholder}
            className="mt-2 font-mono"
            value={value}
            aria-invalid={invalid}
            onChange={(e) => setValue(e.target.value.replace(/\D/g, "").slice(0, 5))}
          />
        </div>
        <Button type="submit" variant="secondary" disabled={invalid || unchanged || sending}>
          {sending && <Loader2 className="h-4 w-4 animate-spin" />}
          {t.common.save}
        </Button>
      </div>
      {invalid && <p className="text-xs text-critical">{t.connect.pointOfSale.range}</p>}
      {suggested.length > 0 && (
        <div className="flex flex-wrap items-center gap-2 text-xs text-subtle">
          {t.connect.pointOfSale.enabled}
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
          {t.connect.pointOfSale.none}
        </p>
      )}
    </form>
  );
}
