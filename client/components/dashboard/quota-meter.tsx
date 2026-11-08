import { AlertTriangle, OctagonAlert } from "lucide-react";
import { Card } from "@/components/ui/card";
import { cn, formatearNumero } from "@/lib/utils";

/**
 * Uso de la cuota mensual. La pista es un paso oscuro de la misma rampa azul que el relleno; al
 * acercarse al límite el relleno pasa a advertencia y luego a crítico, siempre con ícono y texto.
 */
export function QuotaMeter({ usadas, cuota }: { usadas: number; cuota: number }) {
  const proporcion = cuota > 0 ? usadas / cuota : 0;
  const porcentaje = Math.round(proporcion * 100);
  const estado = proporcion >= 1 ? "critico" : proporcion >= 0.8 ? "advertencia" : "normal";

  return (
    <Card className="flex flex-col p-5">
      <p className="text-[13px] text-muted">Cuota mensual del plan</p>
      <p className="mt-3 text-3xl font-semibold tracking-tight">
        {porcentaje}
        <span className="text-xl text-muted">%</span>
      </p>
      <div
        role="meter"
        aria-label="Uso de la cuota mensual"
        aria-valuemin={0}
        aria-valuemax={cuota}
        aria-valuenow={usadas}
        className="mt-4 h-2 w-full overflow-hidden rounded-full bg-accent-track"
      >
        <div
          className={cn(
            "h-full rounded-full transition-[width] duration-500",
            estado === "critico" ? "bg-critical" : estado === "advertencia" ? "bg-warning" : "bg-accent",
          )}
          style={{ width: `${Math.min(100, Math.max(porcentaje, usadas > 0 ? 2 : 0))}%` }}
        />
      </div>
      <p className="mt-2 text-xs text-muted">
        <span className="font-medium text-foreground">{formatearNumero(usadas)}</span> de {formatearNumero(cuota)} facturas
      </p>
      {estado !== "normal" && (
        <p className="mt-2 flex items-center gap-1.5 text-xs text-foreground">
          {estado === "critico" ? (
            <OctagonAlert className="h-3.5 w-3.5 text-critical" aria-hidden />
          ) : (
            <AlertTriangle className="h-3.5 w-3.5 text-warning" aria-hidden />
          )}
          {estado === "critico" ? "Cuota superada" : "Cerca del límite"}
        </p>
      )}
    </Card>
  );
}
