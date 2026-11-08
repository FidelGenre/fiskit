import type { ReactNode } from "react";

export function Notice({ tone, children }: { tone: "error" | "info"; children: ReactNode }) {
  return (
    <p
      role={tone === "error" ? "alert" : "status"}
      className={
        tone === "error"
          ? "rounded-md border border-critical/30 bg-critical/10 px-3 py-2 text-[13px] text-foreground"
          : "rounded-md border border-border bg-surface-raised px-3 py-2 text-[13px] text-muted"
      }
    >
      {children}
    </p>
  );
}
