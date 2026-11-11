import { Loader2 } from "lucide-react";
import { cn } from "@/lib/utils";

/** A placeholder with a light sweeping across it while the content loads. */
export function Skeleton({ className }: { className?: string }) {
  return <div className={cn("skeleton rounded-md bg-surface-raised", className)} aria-hidden />;
}

/** A table-shaped placeholder: header and rows with bars of different widths, plus a small spinner. */
export function TableSkeleton({ rows = 6, columns = 5, label }: { rows?: number; columns?: number; label?: string }) {
  const widths = ["w-24", "w-40", "w-28", "w-16", "w-20", "w-32"];
  return (
    <div className="overflow-hidden rounded-xl border border-border bg-surface" role="status" aria-live="polite">
      <div className="flex items-center justify-between border-b border-border px-5 py-3">
        <div className="flex gap-8">
          {Array.from({ length: columns }, (_, i) => (
            <Skeleton key={i} className="h-3 w-14" />
          ))}
        </div>
        <Loader2 className="h-3.5 w-3.5 animate-spin text-subtle" aria-hidden />
        {label && <span className="sr-only">{label}</span>}
      </div>
      <div className="divide-y divide-border">
        {Array.from({ length: rows }, (_, row) => (
          <div key={row} className="flex items-center gap-8 px-5 py-4" style={{ opacity: 1 - row * 0.12 }}>
            {Array.from({ length: columns }, (_, column) => (
              <Skeleton key={column} className={cn("h-3.5", widths[(row + column) % widths.length])} />
            ))}
          </div>
        ))}
      </div>
    </div>
  );
}
