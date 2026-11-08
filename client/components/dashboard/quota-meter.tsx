import { AlertTriangle, OctagonAlert } from "lucide-react";
import { Card } from "@/components/ui/card";
import { cn, formatNumber } from "@/lib/utils";

/**
 * Monthly quota usage. The track is a dark step of the same blue ramp as the fill; near the limit the
 * fill switches to warning and then critical, always with an icon and text.
 */
export function QuotaMeter({ used, quota }: { used: number; quota: number }) {
  const ratio = quota > 0 ? used / quota : 0;
  const percentage = Math.round(ratio * 100);
  const status = ratio >= 1 ? "critico" : ratio >= 0.8 ? "advertencia" : "normal";

  return (
    <Card className="flex flex-col p-5">
      <p className="text-[13px] text-muted">Cuota mensual del plan</p>
      <p className="mt-3 text-3xl font-semibold tracking-tight">
        {percentage}
        <span className="text-xl text-muted">%</span>
      </p>
      <div
        role="meter"
        aria-label="Uso de la cuota mensual"
        aria-valuemin={0}
        aria-valuemax={quota}
        aria-valuenow={used}
        className="mt-4 h-2 w-full overflow-hidden rounded-full bg-accent-track"
      >
        <div
          className={cn(
            "h-full rounded-full transition-[width] duration-500",
            status === "critico" ? "bg-critical" : status === "advertencia" ? "bg-warning" : "bg-accent",
          )}
          style={{ width: `${Math.min(100, Math.max(percentage, used > 0 ? 2 : 0))}%` }}
        />
      </div>
      <p className="mt-2 text-xs text-muted">
        <span className="font-medium text-foreground">{formatNumber(used)}</span> de {formatNumber(quota)} facturas
      </p>
      {status !== "normal" && (
        <p className="mt-2 flex items-center gap-1.5 text-xs text-foreground">
          {status === "critico" ? (
            <OctagonAlert className="h-3.5 w-3.5 text-critical" aria-hidden />
          ) : (
            <AlertTriangle className="h-3.5 w-3.5 text-warning" aria-hidden />
          )}
          {status === "critico" ? "Cuota superada" : "Cerca del límite"}
        </p>
      )}
    </Card>
  );
}
