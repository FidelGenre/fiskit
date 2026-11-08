import Link from "next/link";
import type { ReactNode } from "react";
import { Logo } from "@/components/brand/logo";
import { Card } from "@/components/ui/card";

/** Shared frame for the login and sign-up screens. */
export function AuthShell({
  title,
  description,
  pie,
  children,
}: {
  title: string;
  description: string;
  pie: ReactNode;
  children: ReactNode;
}) {
  return (
    <main className="bg-grid flex min-h-screen flex-col items-center justify-center px-4 py-12">
      <Link href="/" aria-label="Inicio" className="mb-8">
        <Logo />
      </Link>
      <Card className="w-full max-w-sm p-6 sm:p-8">
        <h1 className="text-lg font-semibold tracking-tight">{title}</h1>
        <p className="mt-1 text-[13px] text-muted">{description}</p>
        <div className="mt-6">{children}</div>
      </Card>
      <p className="mt-6 text-[13px] text-muted">{pie}</p>
    </main>
  );
}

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
