import { ArrowDownRight, ArrowUpRight, Minus } from "lucide-react";
import type { ReactNode } from "react";
import { Card } from "@/components/ui/card";
import { cn } from "@/lib/utils";

/**
 * Indicator with label, value and change. The change is colored by whether going up is good; the
 * number uses text ink and color appears only on the arrow, which always goes with the sign.
 */
export function StatTile({
  label,
  value,
  change,
  upIsGood = true,
  detail,
  large,
  className,
  children,
}: {
  label: string;
  value: string;
  change?: { text: string; direction: "sube" | "baja" | "igual"; reference: string } | null;
  upIsGood?: boolean;
  detail?: string;
  large?: boolean;
  className?: string;
  children?: ReactNode;
}) {
  return (
    <Card className={cn("flex flex-col p-5", className)}>
      <p className="text-[13px] text-muted">{label}</p>
      <p className={cn("mt-3 font-semibold tracking-tight", large ? "text-5xl sm:text-6xl" : "text-3xl")}>{value}</p>
      {change && <Change {...change} upIsGood={upIsGood} />}
      {detail && <p className="mt-1.5 text-xs text-subtle">{detail}</p>}
      {children}
    </Card>
  );
}

function Change({
  text,
  direction,
  reference,
  upIsGood,
}: {
  text: string;
  direction: "sube" | "baja" | "igual";
  reference: string;
  upIsGood: boolean;
}) {
  const good = direction === "igual" ? null : (direction === "sube") === upIsGood;
  const Icon = direction === "sube" ? ArrowUpRight : direction === "baja" ? ArrowDownRight : Minus;
  return (
    <p className="mt-2 flex items-center gap-1 text-xs text-muted">
      <Icon
        className={cn("h-3.5 w-3.5", good === null ? "text-subtle" : good ? "text-good" : "text-critical")}
        aria-label={direction === "igual" ? "sin cambios" : direction === "sube" ? "aumentó" : "disminuyó"}
      />
      <span className="font-medium text-foreground">{text}</span>
      <span>{reference}</span>
    </p>
  );
}
