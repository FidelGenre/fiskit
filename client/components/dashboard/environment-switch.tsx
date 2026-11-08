"use client";

import { useOptimistic, useTransition } from "react";
import { useRouter } from "next/navigation";
import { cambiarAmbiente } from "@/app/actions";
import type { Environment } from "@/lib/types";
import { cn } from "@/lib/utils";

const OPCIONES: { valor: Environment; etiqueta: string }[] = [
  { valor: "test", etiqueta: "Test" },
  { valor: "live", etiqueta: "Producción" },
];

export function EnvironmentSwitch({ ambiente }: { ambiente: Environment }) {
  const router = useRouter();
  const [pendiente, iniciar] = useTransition();
  const [optimista, setOptimista] = useOptimistic(ambiente);

  return (
    <div
      role="radiogroup"
      aria-label="Ambiente"
      className={cn("flex h-8 items-center rounded-md border border-border bg-surface p-0.5", pendiente && "opacity-80")}
    >
      {OPCIONES.map(({ valor, etiqueta }) => {
        const seleccionado = optimista === valor;
        return (
          <button
            key={valor}
            role="radio"
            aria-checked={seleccionado}
            onClick={() =>
              iniciar(async () => {
                setOptimista(valor);
                await cambiarAmbiente(valor);
                router.refresh();
              })
            }
            className={cn(
              "flex h-full items-center gap-1.5 rounded-[5px] px-2.5 text-xs font-medium transition-all",
              seleccionado ? "bg-surface-raised text-foreground shadow-[0_0_0_1px_var(--border-strong)]" : "text-muted hover:text-foreground",
            )}
          >
            <span className={cn("h-1.5 w-1.5 rounded-full", valor === "test" ? "bg-warning" : "bg-good")} aria-hidden />
            {etiqueta}
          </button>
        );
      })}
    </div>
  );
}
