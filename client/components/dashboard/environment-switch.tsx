"use client";

import { useEffect, useOptimistic, useRef, useState, useTransition } from "react";
import { useRouter } from "next/navigation";
import { FlaskConical, Loader2, ShieldCheck } from "lucide-react";
import { changeEnvironment } from "@/app/actions";
import type { Environment } from "@/lib/types";
import { cn } from "@/lib/utils";
import { useMessages } from "@/components/i18n/i18n-provider";

/**
 * Test / Production switch. Changing it is a big deal (production invoices have tax validity), so the
 * change is visible: the page blurs with a spinner while it loads, and a notice confirms where you are.
 */
export function EnvironmentSwitch({ environment }: { environment: Environment }) {
  const router = useRouter();
  const [pendingRequest, start] = useTransition();
  const [optimistic, setOptimistic] = useOptimistic(environment);
  const [target, setTarget] = useState<Environment | null>(null);
  const [notice, setNotice] = useState<Environment | null>(null);
  const wasPending = useRef(false);
  const { t } = useMessages();
  const e = t.dashboard.environmentChange;
  const options: { value: Environment; label: string }[] = [
    { value: "test", label: t.common.test },
    { value: "live", label: t.common.production },
  ];

  // When the switch finishes, confirm the new environment for a few seconds
  useEffect(() => {
    if (pendingRequest) {
      wasPending.current = true;
      return;
    }
    if (!wasPending.current || !target) return;
    wasPending.current = false;
    setNotice(target);
    const timer = setTimeout(() => setNotice(null), 3500);
    return () => clearTimeout(timer);
  }, [pendingRequest, target]);

  return (
    <>
      <div
        role="radiogroup"
        aria-label={t.common.environment}
        className="flex h-8 items-center rounded-md border border-border bg-surface p-0.5"
      >
        {options.map(({ value, label }) => {
          const selected = optimistic === value;
          return (
            <button
              key={value}
              role="radio"
              aria-checked={selected}
              disabled={pendingRequest}
              onClick={() => {
                if (selected) return;
                setTarget(value);
                setNotice(null);
                start(async () => {
                  setOptimistic(value);
                  await changeEnvironment(value);
                  router.refresh();
                });
              }}
              className={cn(
                "flex h-full items-center gap-1.5 rounded-[5px] px-2.5 text-xs font-medium transition-all",
                selected && value === "test" && "bg-warning/15 text-foreground shadow-[0_0_0_1px_rgb(250_178_25/0.45)]",
                selected && value === "live" && "bg-good/15 text-foreground shadow-[0_0_0_1px_rgb(12_163_12/0.5)]",
                !selected && "text-muted hover:text-foreground",
              )}
            >
              <span className={cn("h-1.5 w-1.5 rounded-full", value === "test" ? "bg-warning" : "bg-good")} aria-hidden />
              {label}
            </button>
          );
        })}
      </div>

      {pendingRequest && target && (
        <div className="fixed inset-0 z-50 grid place-items-center bg-background/50 backdrop-blur-sm" role="status" aria-live="polite">
          <div className="flex items-center gap-3 rounded-lg border border-border bg-surface px-5 py-4 text-sm shadow-2xl">
            <Loader2 className="h-4 w-4 animate-spin text-muted" aria-hidden />
            {e.switching(target === "live" ? t.common.production : t.common.test)}
          </div>
        </div>
      )}

      {notice && (
        <div
          role="status"
          aria-live="polite"
          className={cn(
            "fixed left-1/2 top-20 z-50 flex max-w-[calc(100vw-2rem)] -translate-x-1/2 items-start gap-3 rounded-lg border bg-surface px-4 py-3 text-sm shadow-2xl",
            notice === "live" ? "border-good/40" : "border-warning/40",
          )}
        >
          {notice === "live" ? (
            <ShieldCheck className="mt-0.5 h-4 w-4 shrink-0 text-good" aria-hidden />
          ) : (
            <FlaskConical className="mt-0.5 h-4 w-4 shrink-0 text-warning" aria-hidden />
          )}
          <div>
            <p className="font-medium">{notice === "live" ? e.nowLive : e.nowTest}</p>
            <p className="mt-0.5 text-[13px] text-muted">{notice === "live" ? e.nowLiveDetail : e.nowTestDetail}</p>
          </div>
        </div>
      )}
    </>
  );
}
