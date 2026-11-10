"use client";

import { useEffect, useState, useTransition } from "react";
import { useRouter } from "next/navigation";
import { Loader2 } from "lucide-react";
import { changeLanguage } from "@/app/actions";
import { useMessages } from "@/components/i18n/i18n-provider";
import { LOCALES, type Locale } from "@/lib/i18n/locales";
import { cn } from "@/lib/utils";

/** Shown while loading the other language, already in that language. */
const SWITCHING: Record<Locale, string> = { es: "Cambiando a español…", en: "Switching to English…" };
/** Where the page was when the language changed, to return there after the reload. */
const SCROLL_KEY = "fiskit:language-scroll";
const LOCALE_PREFIX = new RegExp(`^/(${LOCALES.join("|")})(?=/|$)`);

function withoutLocale(path: string) {
  return path.replace(LOCALE_PREFIX, "") || "/";
}

/**
 * ES | EN switch. The choice is stored in a cookie and the page reloads in the new language; meanwhile the
 * page blurs with a spinner, like the environment switch.
 */
export function LanguageSwitch({ className }: { className?: string }) {
  const { locale, t } = useMessages();
  const router = useRouter();
  const [pending, start] = useTransition();
  const [target, setTarget] = useState<Locale | null>(null);

  // The page reloads (or re-renders) in the other language: come back to where the person was
  useEffect(() => {
    if (pending) return;
    try {
      const saved = JSON.parse(sessionStorage.getItem(SCROLL_KEY) ?? "null") as { path: string; y: number } | null;
      if (!saved || saved.path !== withoutLocale(location.pathname)) return;
      sessionStorage.removeItem(SCROLL_KEY);
      requestAnimationFrame(() => window.scrollTo({ top: saved.y, behavior: "instant" }));
    } catch {
      // Without storage the page simply starts at the top
    }
  }, [pending]);

  function choose(next: Locale) {
    if (next === locale || pending) return;
    try {
      sessionStorage.setItem(SCROLL_KEY, JSON.stringify({ path: withoutLocale(location.pathname), y: window.scrollY }));
    } catch {
      // Without storage, nothing to restore
    }
    setTarget(next);
    start(async () => {
      await changeLanguage(next);
      // A URL that names its language (/es/guide) wins over the cookie: change it in the URL too
      const path = location.pathname;
      if (LOCALE_PREFIX.test(path)) {
        router.replace(path.replace(LOCALE_PREFIX, `/${next}`) + location.search + location.hash, { scroll: false });
      } else {
        router.refresh();
      }
    });
  }

  return (
    <>
      <div
        role="radiogroup"
        aria-label={t.common.language}
        className={cn("flex h-8 items-center rounded-md border border-border bg-surface p-0.5", className)}
      >
        {LOCALES.map((option) => {
          const selected = (pending && target ? target : locale) === option;
          return (
            <button
              key={option}
              type="button"
              role="radio"
              aria-checked={option === locale}
              lang={option}
              disabled={pending}
              onClick={() => choose(option)}
              className={cn(
                "flex h-full items-center rounded-[5px] px-2 font-mono text-[11px] font-medium uppercase transition-all",
                selected
                  ? "bg-accent/15 text-foreground shadow-[0_0_0_1px_rgb(57_135_229/0.5)]"
                  : "text-muted hover:text-foreground",
              )}
            >
              {option}
            </button>
          );
        })}
      </div>

      {pending && target && (
        <div className="fixed inset-0 z-50 grid place-items-center bg-background/50 backdrop-blur-sm" role="status" aria-live="polite">
          <div lang={target} className="flex items-center gap-3 rounded-lg border border-border bg-surface px-5 py-4 text-sm shadow-2xl">
            <Loader2 className="h-4 w-4 animate-spin text-muted" aria-hidden />
            {SWITCHING[target]}
          </div>
        </div>
      )}
    </>
  );
}
