import { ArrowDownRight, ArrowUpRight, Minus } from "lucide-react";
import type { ReactNode } from "react";
import { Card } from "@/components/ui/card";
import { cn } from "@/lib/utils";

/**
 * Indicador con etiqueta, valor y variación. La variación se pinta según si subir es bueno; el
 * número va en tinta de texto y el color solo en la flecha, que siempre acompaña al signo.
 */
export function StatTile({
  etiqueta,
  valor,
  variacion,
  subirEsBueno = true,
  detalle,
  grande,
  className,
  children,
}: {
  etiqueta: string;
  valor: string;
  variacion?: { texto: string; direccion: "sube" | "baja" | "igual"; referencia: string } | null;
  subirEsBueno?: boolean;
  detalle?: string;
  grande?: boolean;
  className?: string;
  children?: ReactNode;
}) {
  return (
    <Card className={cn("flex flex-col p-5", className)}>
      <p className="text-[13px] text-muted">{etiqueta}</p>
      <p className={cn("mt-3 font-semibold tracking-tight", grande ? "text-5xl sm:text-6xl" : "text-3xl")}>{valor}</p>
      {variacion && <Variacion {...variacion} subirEsBueno={subirEsBueno} />}
      {detalle && <p className="mt-1.5 text-xs text-subtle">{detalle}</p>}
      {children}
    </Card>
  );
}

function Variacion({
  texto,
  direccion,
  referencia,
  subirEsBueno,
}: {
  texto: string;
  direccion: "sube" | "baja" | "igual";
  referencia: string;
  subirEsBueno: boolean;
}) {
  const bueno = direccion === "igual" ? null : (direccion === "sube") === subirEsBueno;
  const Icono = direccion === "sube" ? ArrowUpRight : direccion === "baja" ? ArrowDownRight : Minus;
  return (
    <p className="mt-2 flex items-center gap-1 text-xs text-muted">
      <Icono
        className={cn("h-3.5 w-3.5", bueno === null ? "text-subtle" : bueno ? "text-good" : "text-critical")}
        aria-label={direccion === "igual" ? "sin cambios" : direccion === "sube" ? "aumentó" : "disminuyó"}
      />
      <span className="font-medium text-foreground">{texto}</span>
      <span>{referencia}</span>
    </p>
  );
}
