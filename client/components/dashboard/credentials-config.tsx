"use client";

import { useState, type FormEvent } from "react";
import { CheckCircle2, Loader2, LockKeyhole, ShieldCheck } from "lucide-react";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import { Input, Label } from "@/components/ui/input";
import { Dropzone } from "@/components/dashboard/dropzone";
import type { ApiError, Credential, Environment } from "@/lib/types";
import { cn, cuitValido, formatearCuit, formatearFecha } from "@/lib/utils";

type Errores = Partial<Record<"cuit" | "certificate" | "private_key" | "general", string>>;

/** XX-XXXXXXXX-X mientras se escribe. */
function mascaraCuit(valor: string) {
  const d = valor.replace(/\D/g, "").slice(0, 11);
  if (d.length <= 2) return d;
  if (d.length <= 10) return `${d.slice(0, 2)}-${d.slice(2)}`;
  return `${d.slice(0, 2)}-${d.slice(2, 10)}-${d.slice(10)}`;
}

export function CredentialsConfig({ inicial }: { inicial: Credential[] }) {
  const [ambiente, setAmbiente] = useState<Environment>("test");
  const [cuit, setCuit] = useState("");
  const [certificado, setCertificado] = useState<File | null>(null);
  const [clave, setClave] = useState<File | null>(null);
  const [errores, setErrores] = useState<Errores>({});
  const [enviando, setEnviando] = useState(false);
  const [exito, setExito] = useState<Credential | null>(null);
  const [credenciales, setCredenciales] = useState<Credential[]>(inicial);

  /** Se llama solo después de guardar: la carga inicial la hace el servidor. */
  async function cargar() {
    const respuesta = await fetch("/api/internal/credentials");
    if (respuesta.ok) setCredenciales(await respuesta.json());
  }

  const cuitCompleto = cuit.replace(/\D/g, "").length === 11;
  const cuitInvalido = cuitCompleto && !cuitValido(cuit);
  const listo = cuitCompleto && !cuitInvalido && certificado && clave && !enviando;

  async function enviar(evento: FormEvent) {
    evento.preventDefault();
    if (!certificado || !clave) return;
    setEnviando(true);
    setErrores({});
    setExito(null);
    const datos = new FormData();
    datos.set("environment", ambiente);
    datos.set("cuit", cuit);
    datos.set("certificate", certificado);
    datos.set("private_key", clave);
    try {
      const respuesta = await fetch("/api/internal/credentials", { method: "POST", body: datos });
      const cuerpo = await respuesta.json();
      if (!respuesta.ok) {
        const { message, param } = (cuerpo as ApiError).error;
        const campo = param === "cuit" || param === "certificate" || param === "private_key" ? param : "general";
        setErrores({ [campo]: message });
        return;
      }
      setExito(cuerpo as Credential);
      setCertificado(null);
      setClave(null);
      await cargar();
    } catch {
      setErrores({ general: "No se pudo conectar con el servidor" });
    } finally {
      setEnviando(false);
    }
  }

  return (
    <div className="grid grid-cols-1 gap-6 lg:grid-cols-[minmax(0,1fr)_340px]">
      <Card>
        <form onSubmit={enviar} className="flex flex-col gap-6 p-6" noValidate>
          <div>
            <Label>Ambiente</Label>
            <div role="radiogroup" aria-label="Ambiente" className="mt-2 grid grid-cols-2 gap-2">
              {(
                [
                  { valor: "test", titulo: "Homologación", detalle: "wsaahomo / wswhomo" },
                  { valor: "live", titulo: "Producción", detalle: "Comprobantes con validez fiscal" },
                ] as const
              ).map((opcion) => (
                <button
                  key={opcion.valor}
                  type="button"
                  role="radio"
                  aria-checked={ambiente === opcion.valor}
                  onClick={() => setAmbiente(opcion.valor)}
                  className={cn(
                    "rounded-lg border px-4 py-3 text-left transition-all",
                    ambiente === opcion.valor
                      ? "border-foreground/70 bg-surface-raised shadow-[0_0_0_1px_rgb(237_237_237/0.15)]"
                      : "border-border hover:border-border-strong",
                  )}
                >
                  <span className="flex items-center gap-2 text-sm font-medium">
                    <span className={cn("h-1.5 w-1.5 rounded-full", opcion.valor === "test" ? "bg-warning" : "bg-good")} aria-hidden />
                    {opcion.titulo}
                  </span>
                  <span className="mt-0.5 block text-xs text-subtle">{opcion.detalle}</span>
                </button>
              ))}
            </div>
          </div>

          <div>
            <Label htmlFor="cuit">CUIT del emisor</Label>
            <Input
              id="cuit"
              inputMode="numeric"
              autoComplete="off"
              placeholder="20-12345678-9"
              className="mt-2 max-w-xs font-mono"
              value={cuit}
              aria-invalid={cuitInvalido || Boolean(errores.cuit)}
              aria-describedby="cuit-ayuda"
              onChange={(e) => setCuit(mascaraCuit(e.target.value))}
            />
            <p id="cuit-ayuda" className={cn("mt-1.5 text-xs", cuitInvalido || errores.cuit ? "text-critical" : "text-subtle")}>
              {errores.cuit ?? (cuitInvalido ? "El dígito verificador no es válido" : "Debe coincidir con el SERIALNUMBER del certificado.")}
            </p>
          </div>

          <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
            <Dropzone
              etiqueta="Certificado"
              ayuda=".crt, .pem o .cer · máx. 64 KB"
              extensiones={[".crt", ".pem", ".cer"]}
              archivo={certificado}
              error={errores.certificate}
              onCambio={(archivo, error) => {
                setCertificado(archivo);
                setErrores((e) => ({ ...e, certificate: error ?? undefined }));
              }}
            />
            <Dropzone
              etiqueta="Clave privada"
              ayuda=".key o .pem sin contraseña · máx. 64 KB"
              extensiones={[".key", ".pem"]}
              archivo={clave}
              error={errores.private_key}
              onCambio={(archivo, error) => {
                setClave(archivo);
                setErrores((e) => ({ ...e, private_key: error ?? undefined }));
              }}
            />
          </div>

          {errores.general && (
            <p role="alert" className="rounded-md border border-critical/40 bg-critical/10 px-4 py-2.5 text-sm">
              {errores.general}
            </p>
          )}
          {exito && (
            <p role="status" className="flex items-center gap-2 rounded-md border border-good/30 bg-good/10 px-4 py-2.5 text-sm">
              <CheckCircle2 className="h-4 w-4 text-good" aria-hidden />
              Certificado de {formatearCuit(exito.cuit)} guardado. Vence el {formatearFecha(exito.valid_until)}.
            </p>
          )}

          <div className="flex flex-col-reverse gap-3 border-t border-border pt-5 sm:flex-row sm:items-center sm:justify-between">
            <p className="flex items-center gap-1.5 text-xs text-subtle">
              <LockKeyhole className="h-3.5 w-3.5" aria-hidden />
              Se cifran con AES-256-GCM antes de guardarse y nunca se vuelven a mostrar.
            </p>
            <Button type="submit" disabled={!listo}>
              {enviando && <Loader2 className="h-4 w-4 animate-spin" />}
              Guardar certificado
            </Button>
          </div>
        </form>
      </Card>

      <ListaCredenciales credenciales={credenciales} />
    </div>
  );
}

function ListaCredenciales({ credenciales }: { credenciales: Credential[] }) {
  // Hora fijada al montar: el render queda puro y los días restantes no cambian entre renders
  const [ahora] = useState(() => Date.now());
  return (
    <Card className="h-fit">
      <div className="flex items-center gap-2 border-b border-border px-5 py-4">
        <ShieldCheck className="h-4 w-4 text-subtle" aria-hidden />
        <h2 className="text-sm font-medium">Certificados cargados</h2>
      </div>
      {credenciales.length === 0 ? (
        <p className="px-5 py-8 text-center text-[13px] text-muted">Todavía no subiste ningún certificado.</p>
      ) : (
        <ul className="divide-y divide-border">
          {credenciales.map((c) => {
            const dias = Math.ceil((new Date(c.valid_until).getTime() - ahora) / 86_400_000);
            return (
              <li key={c.id} className={cn("px-5 py-3.5", c.status !== "active" && "opacity-55")}>
                <div className="flex items-center justify-between gap-2">
                  <p className="font-mono text-[13px]">{formatearCuit(c.cuit)}</p>
                  {c.status === "active" ? (
                    <Badge tone={c.environment === "test" ? "warning" : "good"}>{c.environment === "test" ? "Homologación" : "Producción"}</Badge>
                  ) : (
                    <Badge>Reemplazado</Badge>
                  )}
                </div>
                <p className={cn("mt-1 text-xs", c.status === "active" && dias <= 30 ? "text-warning" : "text-subtle")}>
                  {c.status === "active" && dias <= 30 ? `Vence en ${dias} días` : `Vence el ${formatearFecha(c.valid_until)}`}
                </p>
              </li>
            );
          })}
        </ul>
      )}
    </Card>
  );
}
