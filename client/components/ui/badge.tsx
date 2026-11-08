import { cn } from "@/lib/utils";
import type { HTMLAttributes } from "react";

type Tone = "neutral" | "good" | "warning" | "critical" | "accent";

const tones: Record<Tone, string> = {
  neutral: "border-border text-muted",
  good: "border-good/30 text-foreground",
  warning: "border-warning/30 text-foreground",
  critical: "border-critical/40 text-foreground",
  accent: "border-accent/40 text-foreground",
};

const points: Record<Tone, string> = {
  neutral: "bg-subtle",
  good: "bg-good",
  warning: "bg-warning",
  critical: "bg-critical",
  accent: "bg-accent",
};

/** The color goes on the dot, not the text: the status is read from the label. */
export function Badge({ tone = "neutral", className, children, ...props }: HTMLAttributes<HTMLSpanElement> & { tone?: Tone }) {
  return (
    <span
      className={cn(
        "inline-flex items-center gap-1.5 rounded-full border bg-surface-raised px-2 py-0.5 text-xs font-medium",
        tones[tone],
        className,
      )}
      {...props}
    >
      <span className={cn("h-1.5 w-1.5 rounded-full", points[tone])} aria-hidden />
      {children}
    </span>
  );
}
