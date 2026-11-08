"use client";

import { useEffect, useState } from "react";
import { Eye, EyeOff, KeyRound, Loader2, Plus, ShieldAlert } from "lucide-react";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import { CopyButton } from "@/components/dashboard/copy-button";
import type { ApiError, ApiKey, Environment } from "@/lib/types";
import { cn, formatDate, formatDateTime } from "@/lib/utils";

const SECTIONS: { environment: Environment; title: string; description: string }[] = [
  { environment: "test", title: "Claves de test", description: "Emiten contra la homologación de ARCA. Sin validez fiscal." },
  { environment: "live", title: "Claves de producción", description: "Emiten comprobantes reales con CAE válido." },
];

export function KeysManager({ initial }: { initial: ApiKey[] }) {
  const [keys, setKeys] = useState<ApiKey[]>(initial);
  const [error, setError] = useState<string | null>(null);
  const [creating, setCreating] = useState<Environment | null>(null);
  const [newKey, setNewKey] = useState<ApiKey | null>(null);

  /** Called only after an action: the server does the initial load. */
  async function load() {
    const response = await fetch("/api/internal/api-keys");
    if (!response.ok) {
      setError(((await response.json()) as ApiError).error?.message ?? "No se pudieron cargar las claves");
      return;
    }
    setError(null);
    setKeys(await response.json());
  }

  async function create(environment: Environment) {
    setCreating(environment);
    try {
      const response = await fetch("/api/internal/api-keys", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ environment: environment }),
      });
      const body = await response.json();
      if (!response.ok) {
        setError((body as ApiError).error.message);
        return;
      }
      setNewKey(body as ApiKey);
      await load();
    } finally {
      setCreating(null);
    }
  }

  async function revoke(id: string) {
    await fetch(`/api/internal/api-keys/${id}/revoke`, { method: "POST" });
    if (newKey?.id === id) setNewKey(null);
    await load();
  }

  return (
    <div className="flex flex-col gap-6">
      {error && (
        <p role="alert" className="rounded-md border border-critical/40 bg-critical/10 px-4 py-2.5 text-sm">
          {error}
        </p>
      )}
      {SECTIONS.map(({ environment, title, description }) => {
        const ofEnvironment = keys.filter((k) => k.environment === environment);
        return (
          <Card key={environment}>
            <div className="flex flex-col gap-3 border-b border-border p-5 sm:flex-row sm:items-center sm:justify-between">
              <div>
                <div className="flex items-center gap-2">
                  <h2 className="text-sm font-medium">{title}</h2>
                  <Badge tone={environment === "test" ? "warning" : "good"}>{environment === "test" ? "Test" : "Producción"}</Badge>
                </div>
                <p className="mt-1 text-[13px] text-muted">{description}</p>
              </div>
              <Button variant="secondary" size="sm" onClick={() => create(environment)} disabled={creating !== null}>
                {creating === environment ? <Loader2 className="h-3.5 w-3.5 animate-spin" /> : <Plus className="h-3.5 w-3.5" />}
                Crear clave
              </Button>
            </div>

            {newKey?.environment === environment && newKey.secret && <NewSecret apiKey={newKey} onClose={() => setNewKey(null)} />}

            {ofEnvironment.length === 0 ? (
              <div className="flex flex-col items-center gap-2 px-5 py-10 text-center">
                <KeyRound className="h-5 w-5 text-subtle" aria-hidden />
                <p className="text-sm text-muted">Todavía no hay claves de {environment === "test" ? "test" : "producción"}.</p>
              </div>
            ) : (
              <ul className="divide-y divide-border">
                {ofEnvironment.map((key) => (
                  <KeyRow key={key.id} apiKey={key} onRevoke={() => revoke(key.id)} />
                ))}
              </ul>
            )}
          </Card>
        );
      })}
    </div>
  );
}

/** The only time the secret is visible: hidden by default, with reveal and copy. */
function NewSecret({ apiKey, onClose }: { apiKey: ApiKey; onClose: () => void }) {
  const [visible, setVisible] = useState(false);
  const secret = apiKey.secret ?? "";
  const hidden = `${secret.slice(0, 8)}${"•".repeat(Math.max(secret.length - 8, 0))}`;
  return (
    <div className="border-b border-border bg-accent/[0.06] p-5">
      <div className="flex items-start gap-2.5">
        <ShieldAlert className="mt-0.5 h-4 w-4 shrink-0 text-accent" aria-hidden />
        <div className="min-w-0 flex-1">
          <p className="text-sm font-medium">Copiá tu clave ahora</p>
          <p className="mt-0.5 text-[13px] text-muted">
            Por seguridad guardamos solo su hash: no la vamos a poder mostrar de nuevo.
          </p>
          <div className="mt-3 flex items-center gap-1 rounded-md border border-border bg-background py-1 pl-3 pr-1">
            <code className="min-w-0 flex-1 truncate font-mono text-[13px]" aria-label="API key">
              {visible ? secret : hidden}
            </code>
            <Button
              variant="ghost"
              size="icon"
              aria-label={visible ? "Ocultar clave" : "Revelar clave"}
              title={visible ? "Ocultar" : "Revelar"}
              onClick={() => setVisible((v) => !v)}
            >
              {visible ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
            </Button>
            <CopyButton value={secret} label="Copiar clave" />
          </div>
          <Button variant="ghost" size="sm" className="mt-2 -ml-3" onClick={onClose}>
            Ya la guardé
          </Button>
        </div>
      </div>
    </div>
  );
}

function KeyRow({ apiKey, onRevoke }: { apiKey: ApiKey; onRevoke: () => void }) {
  const [confirming, setConfirming] = useState(false);
  const revoked = apiKey.revoked_at !== null;

  useEffect(() => {
    if (!confirming) return;
    const timer = setTimeout(() => setConfirming(false), 3000);
    return () => clearTimeout(timer);
  }, [confirming]);

  return (
    <li className={cn("grid grid-cols-1 gap-3 px-5 py-4 sm:grid-cols-[1fr_auto] sm:items-center", revoked && "opacity-60")}>
      <div className="min-w-0">
        <div className="flex flex-wrap items-center gap-2">
          <p className="text-sm font-medium">{apiKey.name}</p>
          {revoked ? <Badge tone="critical">Revocada</Badge> : <Badge tone="good">Activa</Badge>}
        </div>
        <p className="mt-1.5 font-mono text-[13px] text-muted">
          {apiKey.prefix}
          <span className="text-subtle">{"•".repeat(16)}</span>
        </p>
        <p className="mt-1 text-xs text-subtle">
          Creada {formatDate(apiKey.created_at)} · Último uso {apiKey.last_used_at ? formatDateTime(apiKey.last_used_at) : "nunca"}
        </p>
      </div>
      {!revoked && (
        <Button
          variant={confirming ? "danger" : "ghost"}
          size="sm"
          onClick={() => (confirming ? onRevoke() : setConfirming(true))}
        >
          {confirming ? "Confirmar revocación" : "Revocar"}
        </Button>
      )}
    </li>
  );
}
