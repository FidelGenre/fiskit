"use client";

import { useEffect, useTransition } from "react";
import { useRouter } from "next/navigation";
import { changeLanguage } from "@/app/actions";
import { useMessages } from "@/components/i18n/i18n-provider";
import { LOCALES, type Locale } from "@/lib/i18n/locales";
import { cn } from "@/lib/utils";

/** ES | EN switch. The choice is stored in a cookie and the page reloads in the new language. */
export function LanguageSwitch({ className }: { className?: string }) {
  const { locale, t } = useMessages();
  const router = useRouter();
  const [pending, start] = useTransition();

  // The page content fades while the other language loads, instead of jumping
  useEffect(() => {
    if (!pending) return;
    document.documentElement.dataset.switchingLanguage = "";
    return () => {
      delete document.documentElement.dataset.switchingLanguage;
    };
  }, [pending]);

  function choose(next: Locale) {
    if (next === locale) return;
    start(async () => {
      await changeLanguage(next);
      router.refresh();
    });
  }

  return (
    <div
      role="radiogroup"
      aria-label={t.common.language}
      className={cn("flex h-8 items-center rounded-md border border-border bg-surface p-0.5", pending && "opacity-70", className)}
    >
      {LOCALES.map((option) => (
        <button
          key={option}
          type="button"
          role="radio"
          aria-checked={option === locale}
          lang={option}
          onClick={() => choose(option)}
          className={cn(
            "flex h-full items-center rounded-[5px] px-2 font-mono text-[11px] font-medium uppercase transition-colors",
            option === locale ? "bg-surface-raised text-foreground shadow-[0_0_0_1px_var(--border-strong)]" : "text-muted hover:text-foreground",
          )}
        >
          {option}
        </button>
      ))}
    </div>
  );
}
