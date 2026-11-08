import { ArrowDownRight, ArrowUpRight, Minus } from "lucide-react";
import type { ReactNode } from "react";
import { Card } from "@/components/ui/card";
import { cn } from "@/lib/utils";
import { getMessages } from "@/lib/i18n/server";

export type Direction = "up" | "down" | "same";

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
  change?: { text: string; direction: Direction; reference: string } | null;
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

async function Change({
  text,
  direction,
  reference,
  upIsGood,
}: {
  text: string;
  direction: Direction;
  reference: string;
  upIsGood: boolean;
}) {
  const { t } = await getMessages();
  const good = direction === "same" ? null : (direction === "up") === upIsGood;
  const Icon = direction === "up" ? ArrowUpRight : direction === "down" ? ArrowDownRight : Minus;
  return (
    <p className="mt-2 flex items-center gap-1 text-xs text-muted">
      <Icon
        className={cn("h-3.5 w-3.5", good === null ? "text-subtle" : good ? "text-good" : "text-critical")}
        aria-label={t.dashboard.change[direction]}
      />
      <span className="font-medium text-foreground">{text}</span>
      <span>{reference}</span>
    </p>
  );
}
