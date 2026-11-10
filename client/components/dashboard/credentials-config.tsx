"use client";

import { useState, type FormEvent } from "react";
import { CheckCircle2, Loader2, LockKeyhole, ShieldCheck } from "lucide-react";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import { Input, Label } from "@/components/ui/input";
import { Dropzone } from "@/components/dashboard/dropzone";
import type { ApiError, Credential, Environment } from "@/lib/types";
import { cn, isValidCuit, formatCuit, formatDate } from "@/lib/utils";
import { useMessages } from "@/components/i18n/i18n-provider";

type Errors = Partial<Record<"cuit" | "certificate" | "private_key" | "general", string>>;

/** XX-XXXXXXXX-X while typing. */
function maskCuit(value: string) {
  const d = value.replace(/\D/g, "").slice(0, 11);
  if (d.length <= 2) return d;
  if (d.length <= 10) return `${d.slice(0, 2)}-${d.slice(2)}`;
  return `${d.slice(0, 2)}-${d.slice(2, 10)}-${d.slice(10)}`;
}

export function CredentialsConfig({ initial }: { initial: Credential[] }) {
  const [environment, setEnvironment] = useState<Environment>("test");
  const [cuit, setCuit] = useState("");
  const [certificate, setCertificate] = useState<File | null>(null);
  const [key, setKey] = useState<File | null>(null);
  const [errors, setErrors] = useState<Errors>({});
  const [sending, setSending] = useState(false);
  const [success, setSuccess] = useState<Credential | null>(null);
  const [credentials, setCredentials] = useState<Credential[]>(initial);
  const { locale, t } = useMessages();

  /** Called only after saving: the server does the initial load. */
  async function load() {
    const response = await fetch("/api/internal/credentials");
    if (response.ok) setCredentials(await response.json());
  }

  const cuitComplete = cuit.replace(/\D/g, "").length === 11;
  const invalidCuit = cuitComplete && !isValidCuit(cuit);
  const ready = cuitComplete && !invalidCuit && certificate && key && !sending;

  async function send(event: FormEvent) {
    event.preventDefault();
    if (!certificate || !key) return;
    setSending(true);
    setErrors({});
    setSuccess(null);
    const data = new FormData();
    data.set("environment", environment);
    data.set("cuit", cuit);
    data.set("certificate", certificate);
    data.set("private_key", key);
    try {
      const response = await fetch("/api/internal/credentials", { method: "POST", body: data });
      const body = await response.json();
      if (!response.ok) {
        const { message, param } = (body as ApiError).error;
        const field = param === "cuit" || param === "certificate" || param === "private_key" ? param : "general";
        setErrors({ [field]: message });
        return;
      }
      setSuccess(body as Credential);
      setCertificate(null);
      setKey(null);
      await load();
    } catch {
      setErrors({ general: t.common.serverUnreachableShort });
    } finally {
      setSending(false);
    }
  }

  return (
    <div className="grid grid-cols-1 gap-6 lg:grid-cols-[minmax(0,1fr)_340px]">
      <Card>
        <form onSubmit={send} className="flex flex-col gap-6 p-6" noValidate>
          <div>
            <Label>{t.common.environment}</Label>
            <div role="radiogroup" aria-label={t.common.environment} className="mt-2 grid grid-cols-2 gap-2">
              {(
                [
                  { value: "test", title: t.common.testing, detail: t.credentials.testingDetail },
                  { value: "live", title: t.common.production, detail: t.credentials.productionDetail },
                ] as const
              ).map((option) => (
                <button
                  key={option.value}
                  type="button"
                  role="radio"
                  aria-checked={environment === option.value}
                  onClick={() => setEnvironment(option.value)}
                  className={cn(
                    "rounded-lg border px-4 py-3 text-left transition-all",
                    environment === option.value
                      ? "border-foreground/70 bg-surface-raised shadow-[0_0_0_1px_rgb(237_237_237/0.15)]"
                      : "border-border hover:border-border-strong",
                  )}
                >
                  <span className="flex items-center gap-2 text-sm font-medium">
                    <span className={cn("h-1.5 w-1.5 rounded-full", option.value === "test" ? "bg-warning" : "bg-good")} aria-hidden />
                    {option.title}
                  </span>
                  <span className="mt-0.5 block text-xs text-subtle">{option.detail}</span>
                </button>
              ))}
            </div>
          </div>

          <div>
            <Label htmlFor="cuit">{t.credentials.issuerCuit}</Label>
            <Input
              id="cuit"
              inputMode="numeric"
              autoComplete="off"
              placeholder="20-12345678-9"
              className="mt-2 max-w-xs font-mono"
              value={cuit}
              aria-invalid={invalidCuit || Boolean(errors.cuit)}
              aria-describedby="cuit-help"
              onChange={(e) => setCuit(maskCuit(e.target.value))}
            />
            <p id="cuit-help" className={cn("mt-1.5 text-xs", invalidCuit || errors.cuit ? "text-critical" : "text-subtle")}>
              {errors.cuit ?? (invalidCuit ? t.common.invalidCheckDigit : t.credentials.cuitHelp)}
            </p>
          </div>

          <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
            <Dropzone
              label={t.credentials.certificate}
              help={t.credentials.certificateHelp}
              extensions={[".crt", ".pem", ".cer"]}
              file={certificate}
              error={errors.certificate}
              onFileChange={(file, error) => {
                setCertificate(file);
                setErrors((e) => ({ ...e, certificate: error ?? undefined }));
              }}
            />
            <Dropzone
              label={t.credentials.privateKey}
              help={t.credentials.privateKeyHelp}
              extensions={[".key", ".pem"]}
              file={key}
              error={errors.private_key}
              onFileChange={(file, error) => {
                setKey(file);
                setErrors((e) => ({ ...e, private_key: error ?? undefined }));
              }}
            />
          </div>

          {errors.general && (
            <p role="alert" className="rounded-md border border-critical/40 bg-critical/10 px-4 py-2.5 text-sm">
              {errors.general}
            </p>
          )}
          {success && (
            <p role="status" className="flex items-center gap-2 rounded-md border border-good/30 bg-good/10 px-4 py-2.5 text-sm">
              <CheckCircle2 className="h-4 w-4 text-good" aria-hidden />
              {t.credentials.saved(formatCuit(success.cuit), formatDate(success.valid_until, locale))}
            </p>
          )}

          <div className="flex flex-col-reverse gap-3 border-t border-border pt-5 sm:flex-row sm:items-center sm:justify-between">
            <p className="flex items-center gap-1.5 text-xs text-subtle">
              <LockKeyhole className="h-3.5 w-3.5" aria-hidden />
              {t.credentials.encrypted}
            </p>
            <Button type="submit" disabled={!ready}>
              {sending && <Loader2 className="h-4 w-4 animate-spin" />}
              {t.credentials.save}
            </Button>
          </div>
        </form>
      </Card>

      <CredentialList credentials={credentials} />
    </div>
  );
}

function CredentialList({ credentials }: { credentials: Credential[] }) {
  // Time fixed on mount: the render stays pure and the remaining days do not change between renders
  const [now] = useState(() => Date.now());
  const { locale, t } = useMessages();
  return (
    <Card className="h-fit">
      <div className="flex items-center gap-2 border-b border-border px-5 py-4">
        <ShieldCheck className="h-4 w-4 text-subtle" aria-hidden />
        <h2 className="text-sm font-medium">{t.credentials.uploaded}</h2>
      </div>
      {credentials.length === 0 ? (
        <p className="px-5 py-8 text-center text-[13px] text-muted">{t.credentials.empty}</p>
      ) : (
        <ul className="divide-y divide-border">
          {credentials.map((c) => {
            const days = c.valid_until ? Math.ceil((new Date(c.valid_until).getTime() - now) / 86_400_000) : Infinity;
            return (
              <li key={c.id} className={cn("px-5 py-3.5", c.status !== "active" && "opacity-55")}>
                <div className="flex items-center justify-between gap-2">
                  <p className="font-mono text-[13px]">{formatCuit(c.cuit)}</p>
                  {c.status === "active" ? (
                    <Badge tone={c.environment === "test" ? "warning" : "good"}>{c.environment === "test" ? t.common.testing : t.common.production}</Badge>
                  ) : (
                    <Badge>{t.credentials.replaced}</Badge>
                  )}
                </div>
                <p className={cn("mt-1 text-xs", c.status === "active" && days <= 30 ? "text-warning" : "text-subtle")}>
                  {c.delegated
                    ? t.credentials.delegated
                    : c.status === "active" && days <= 30
                      ? t.credentials.expiresIn(days)
                      : t.credentials.expiresOn(formatDate(c.valid_until, locale))}
                </p>
              </li>
            );
          })}
        </ul>
      )}
    </Card>
  );
}
