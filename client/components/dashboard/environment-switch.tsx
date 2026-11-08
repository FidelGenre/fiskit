"use client";

import { useOptimistic, useTransition } from "react";
import { useRouter } from "next/navigation";
import { changeEnvironment } from "@/app/actions";
import type { Environment } from "@/lib/types";
import { cn } from "@/lib/utils";
import { useMessages } from "@/components/i18n/i18n-provider";

export function EnvironmentSwitch({ environment }: { environment: Environment }) {
  const router = useRouter();
  const [pendingRequest, start] = useTransition();
  const [optimistic, setOptimistic] = useOptimistic(environment);
  const { t } = useMessages();
  const options: { value: Environment; label: string }[] = [
    { value: "test", label: t.common.test },
    { value: "live", label: t.common.production },
  ];

  return (
    <div
      role="radiogroup"
      aria-label={t.common.environment}
      className={cn("flex h-8 items-center rounded-md border border-border bg-surface p-0.5", pendingRequest && "opacity-80")}
    >
      {options.map(({ value, label }) => {
        const selected = optimistic === value;
        return (
          <button
            key={value}
            role="radio"
            aria-checked={selected}
            onClick={() =>
              start(async () => {
                setOptimistic(value);
                await changeEnvironment(value);
                router.refresh();
              })
            }
            className={cn(
              "flex h-full items-center gap-1.5 rounded-[5px] px-2.5 text-xs font-medium transition-all",
              selected ? "bg-surface-raised text-foreground shadow-[0_0_0_1px_var(--border-strong)]" : "text-muted hover:text-foreground",
            )}
          >
            <span className={cn("h-1.5 w-1.5 rounded-full", value === "test" ? "bg-warning" : "bg-good")} aria-hidden />
            {label}
          </button>
        );
      })}
    </div>
  );
}
