"use client";

import { useId, useRef, useState, type DragEvent } from "react";
import { FileCheck2, UploadCloud, X } from "lucide-react";
import { cn } from "@/lib/utils";

const TAMANIO_MAXIMO = 64 * 1024;

/** Zona de arrastrar y soltar real, que también abre el selector de archivos con clic o teclado. */
export function Dropzone({
  etiqueta,
  ayuda,
  extensiones,
  archivo,
  error,
  onCambio,
}: {
  etiqueta: string;
  ayuda: string;
  extensiones: string[];
  archivo: File | null;
  error?: string | null;
  onCambio: (archivo: File | null, error: string | null) => void;
}) {
  const id = useId();
  const input = useRef<HTMLInputElement>(null);
  const [arrastrando, setArrastrando] = useState(false);

  function elegir(elegido: File | undefined) {
    if (!elegido) return;
    const extension = elegido.name.slice(elegido.name.lastIndexOf(".")).toLowerCase();
    if (!extensiones.includes(extension)) {
      onCambio(null, `Formato no admitido. Usá ${extensiones.join(", ")}`);
    } else if (elegido.size > TAMANIO_MAXIMO) {
      onCambio(null, "El archivo supera los 64 KB");
    } else {
      onCambio(elegido, null);
    }
  }

  function soltar(evento: DragEvent) {
    evento.preventDefault();
    setArrastrando(false);
    elegir(evento.dataTransfer.files[0]);
  }

  return (
    <div>
      <p className="mb-2 text-[13px] font-medium" id={`${id}-etiqueta`}>
        {etiqueta}
      </p>
      {archivo ? (
        <div className="flex items-center gap-3 rounded-lg border border-border bg-surface-raised px-4 py-3">
          <FileCheck2 className="h-5 w-5 shrink-0 text-good" aria-hidden />
          <div className="min-w-0 flex-1">
            <p className="truncate font-mono text-[13px]">{archivo.name}</p>
            <p className="text-xs text-subtle">{(archivo.size / 1024).toFixed(1)} KB</p>
          </div>
          <button
            type="button"
            onClick={() => onCambio(null, null)}
            className="rounded-md p-1.5 text-subtle transition-colors hover:bg-surface hover:text-foreground"
            aria-label={`Quitar ${archivo.name}`}
          >
            <X className="h-4 w-4" />
          </button>
        </div>
      ) : (
        <div
          role="button"
          tabIndex={0}
          aria-labelledby={`${id}-etiqueta`}
          aria-describedby={`${id}-ayuda`}
          onClick={() => input.current?.click()}
          onKeyDown={(e) => (e.key === "Enter" || e.key === " ") && input.current?.click()}
          onDragOver={(e) => {
            e.preventDefault();
            setArrastrando(true);
          }}
          onDragLeave={() => setArrastrando(false)}
          onDrop={soltar}
          className={cn(
            "group flex cursor-pointer flex-col items-center justify-center gap-2 rounded-lg border border-dashed px-4 py-8 text-center transition-all",
            "focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent/40",
            arrastrando
              ? "border-accent bg-accent/[0.07]"
              : error
                ? "border-critical/60 bg-critical/[0.04]"
                : "border-border-strong bg-background/40 hover:border-subtle hover:bg-surface",
          )}
        >
          <div className="grid h-9 w-9 place-items-center rounded-full border border-border bg-surface-raised transition-transform group-hover:-translate-y-0.5">
            <UploadCloud className={cn("h-4 w-4", arrastrando ? "text-accent" : "text-muted")} aria-hidden />
          </div>
          <p className="text-sm">
            <span className="font-medium text-foreground">Arrastrá el archivo</span>
            <span className="text-muted"> o hacé clic para elegirlo</span>
          </p>
          <p className="text-xs text-subtle" id={`${id}-ayuda`}>
            {ayuda}
          </p>
        </div>
      )}
      {error && <p className="mt-1.5 text-xs text-critical">{error}</p>}
      <input
        ref={input}
        type="file"
        accept={extensiones.join(",")}
        className="hidden"
        onChange={(e) => {
          elegir(e.target.files?.[0]);
          e.target.value = "";
        }}
      />
    </div>
  );
}
