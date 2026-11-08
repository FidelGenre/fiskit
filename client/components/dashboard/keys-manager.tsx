"use client";

import { useEffect, useState } from "react";
import { Eye, EyeOff, KeyRound, Loader2, Plus, ShieldAlert } from "lucide-react";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import { CopyButton } from "@/components/dashboard/copy-button";
import type { ApiError, ApiKey, Environment } from "@/lib/types";
import { cn, formatearFecha, formatearFechaHora } from "@/lib/utils";

const SECCIONES: { ambiente: Environment; titulo: string; descripcion: string }[] = [
  { ambiente: "test", titulo: "Claves de test", descripcion: "Emiten contra la homologación de ARCA. Sin validez fiscal." },
  { ambiente: "live", titulo: "Claves de producción", descripcion: "Emiten comprobantes reales con CAE válido." },
];

export function KeysManager({ inicial }: { inicial: ApiKey[] }) {
  const [claves, setClaves] = useState<ApiKey[]>(inicial);
  const [error, setError] = useState<string | null>(null);
  const [creando, setCreando] = useState<Environment | null>(null);
  const [nueva, setNueva] = useState<ApiKey | null>(null);

  /** Se llama solo después de una acción: la carga inicial la hace el servidor. */
  async function cargar() {
    const respuesta = await fetch("/api/internal/api-keys");
    if (!respuesta.ok) {
      setError(((await respuesta.json()) as ApiError).error?.message ?? "No se pudieron cargar las claves");
      return;
    }
    setError(null);
    setClaves(await respuesta.json());
  }

  async function crear(ambiente: Environment) {
    setCreando(ambiente);
    try {
      const respuesta = await fetch("/api/internal/api-keys", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ environment: ambiente }),
      });
      const cuerpo = await respuesta.json();
      if (!respuesta.ok) {
        setError((cuerpo as ApiError).error.message);
        return;
      }
      setNueva(cuerpo as ApiKey);
      await cargar();
    } finally {
      setCreando(null);
    }
  }

  async function revocar(id: string) {
    await fetch(`/api/internal/api-keys/${id}/revoke`, { method: "POST" });
    if (nueva?.id === id) setNueva(null);
    await cargar();
  }

  return (
    <div className="flex flex-col gap-6">
      {error && (
        <p role="alert" className="rounded-md border border-critical/40 bg-critical/10 px-4 py-2.5 text-sm">
          {error}
        </p>
      )}
      {SECCIONES.map(({ ambiente, titulo, descripcion }) => {
        const deAmbiente = claves.filter((k) => k.environment === ambiente);
        return (
          <Card key={ambiente}>
            <div className="flex flex-col gap-3 border-b border-border p-5 sm:flex-row sm:items-center sm:justify-between">
              <div>
                <div className="flex items-center gap-2">
                  <h2 className="text-sm font-medium">{titulo}</h2>
                  <Badge tone={ambiente === "test" ? "warning" : "good"}>{ambiente === "test" ? "Test" : "Producción"}</Badge>
                </div>
                <p className="mt-1 text-[13px] text-muted">{descripcion}</p>
              </div>
              <Button variant="secondary" size="sm" onClick={() => crear(ambiente)} disabled={creando !== null}>
                {creando === ambiente ? <Loader2 className="h-3.5 w-3.5 animate-spin" /> : <Plus className="h-3.5 w-3.5" />}
                Crear clave
              </Button>
            </div>

            {nueva?.environment === ambiente && nueva.secret && <SecretoNuevo clave={nueva} onCerrar={() => setNueva(null)} />}

            {deAmbiente.length === 0 ? (
              <div className="flex flex-col items-center gap-2 px-5 py-10 text-center">
                <KeyRound className="h-5 w-5 text-subtle" aria-hidden />
                <p className="text-sm text-muted">Todavía no hay claves de {ambiente === "test" ? "test" : "producción"}.</p>
              </div>
            ) : (
              <ul className="divide-y divide-border">
                {deAmbiente.map((clave) => (
                  <FilaClave key={clave.id} clave={clave} onRevocar={() => revocar(clave.id)} />
                ))}
              </ul>
            )}
          </Card>
        );
      })}
    </div>
  );
}

/** Única vez que se ve el secreto: oculto por defecto, con revelar y copiar. */
function SecretoNuevo({ clave, onCerrar }: { clave: ApiKey; onCerrar: () => void }) {
  const [visible, setVisible] = useState(false);
  const secreto = clave.secret ?? "";
  const oculto = `${secreto.slice(0, 8)}${"•".repeat(Math.max(secreto.length - 8, 0))}`;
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
              {visible ? secreto : oculto}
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
            <CopyButton valor={secreto} etiqueta="Copiar clave" />
          </div>
          <Button variant="ghost" size="sm" className="mt-2 -ml-3" onClick={onCerrar}>
            Ya la guardé
          </Button>
        </div>
      </div>
    </div>
  );
}

function FilaClave({ clave, onRevocar }: { clave: ApiKey; onRevocar: () => void }) {
  const [confirmando, setConfirmando] = useState(false);
  const revocada = clave.revoked_at !== null;

  useEffect(() => {
    if (!confirmando) return;
    const temporizador = setTimeout(() => setConfirmando(false), 3000);
    return () => clearTimeout(temporizador);
  }, [confirmando]);

  return (
    <li className={cn("grid grid-cols-1 gap-3 px-5 py-4 sm:grid-cols-[1fr_auto] sm:items-center", revocada && "opacity-60")}>
      <div className="min-w-0">
        <div className="flex flex-wrap items-center gap-2">
          <p className="text-sm font-medium">{clave.name}</p>
          {revocada ? <Badge tone="critical">Revocada</Badge> : <Badge tone="good">Activa</Badge>}
        </div>
        <p className="mt-1.5 font-mono text-[13px] text-muted">
          {clave.prefix}
          <span className="text-subtle">{"•".repeat(16)}</span>
        </p>
        <p className="mt-1 text-xs text-subtle">
          Creada {formatearFecha(clave.created_at)} · Último uso {clave.last_used_at ? formatearFechaHora(clave.last_used_at) : "nunca"}
        </p>
      </div>
      {!revocada && (
        <Button
          variant={confirmando ? "danger" : "ghost"}
          size="sm"
          onClick={() => (confirmando ? onRevocar() : setConfirmando(true))}
        >
          {confirmando ? "Confirmar revocación" : "Revocar"}
        </Button>
      )}
    </li>
  );
}
