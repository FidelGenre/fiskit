import { cn } from "@/lib/utils";
import type { HTMLAttributes } from "react";

type Tono = "neutral" | "good" | "warning" | "critical" | "accent";

const tonos: Record<Tono, string> = {
  neutral: "border-border text-muted",
  good: "border-good/30 text-foreground",
  warning: "border-warning/30 text-foreground",
  critical: "border-critical/40 text-foreground",
  accent: "border-accent/40 text-foreground",
};

const puntos: Record<Tono, string> = {
  neutral: "bg-subtle",
  good: "bg-good",
  warning: "bg-warning",
  critical: "bg-critical",
  accent: "bg-accent",
};

/** El color va en el punto, no en el texto: el estado se lee por la etiqueta. */
export function Badge({ tone = "neutral", className, children, ...props }: HTMLAttributes<HTMLSpanElement> & { tone?: Tono }) {
  return (
    <span
      className={cn(
        "inline-flex items-center gap-1.5 rounded-full border bg-surface-raised px-2 py-0.5 text-xs font-medium",
        tonos[tone],
        className,
      )}
      {...props}
    >
      <span className={cn("h-1.5 w-1.5 rounded-full", puntos[tone])} aria-hidden />
      {children}
    </span>
  );
}
