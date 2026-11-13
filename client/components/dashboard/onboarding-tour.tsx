"use client";

import { useCallback, useEffect, useLayoutEffect, useState } from "react";
import { createPortal } from "react-dom";
import { X } from "lucide-react";
import { Button } from "@/components/ui/button";
import { useMessages } from "@/components/i18n/i18n-provider";

const STORAGE = "fiskit-tour";
/** What each step points at: the first visible element with that data-tour value. */
const TARGETS = ["nav-connect", "nav-company", "new-invoice", "nav-integrations", "billing", "environment"] as const;
const PAD = 8;

type Saved = { step: number; done: boolean };

function read(): Saved {
  try {
    const value = JSON.parse(localStorage.getItem(STORAGE) ?? "null") as Saved | null;
    return value ?? { step: 0, done: false };
  } catch {
    return { step: 0, done: false };
  }
}

function write(value: Saved) {
  try {
    localStorage.setItem(STORAGE, JSON.stringify(value));
  } catch {
    // Without storage the tour simply starts again next time
  }
}

/** The visible element for a step: the sidebar link on wide screens, the top nav on phones. */
function find(target: string): HTMLElement | null {
  const all = Array.from(document.querySelectorAll<HTMLElement>(`[data-tour="${target}"]`));
  return all.find((element) => element.offsetParent !== null && element.getBoundingClientRect().width > 0) ?? null;
}

/**
 * The first visit's walk through the dashboard: the rest of the page dims and blurs, and a hole shows what
 * to touch, with Next, Back and Skip. It remembers where it stopped, and the home page can start it again.
 */
export function OnboardingTour({ restartLabel }: { restartLabel: string }) {
  const { t } = useMessages();
  const m = t.tour;
  const [step, setStep] = useState<number | null>(null);
  const [rect, setRect] = useState<DOMRect | null>(null);

  // Starts on its own on the first visit, from where it was left
  useEffect(() => {
    const saved = read();
    if (!saved.done) {
      const timer = setTimeout(() => setStep(Math.min(saved.step, TARGETS.length - 1)), 600);
      return () => clearTimeout(timer);
    }
  }, []);

  const measure = useCallback(() => {
    if (step === null) return;
    const element = find(TARGETS[step]);
    setRect(element ? element.getBoundingClientRect() : null);
  }, [step]);

  useLayoutEffect(() => {
    if (step === null) return;
    const element = find(TARGETS[step]);
    element?.scrollIntoView({ block: "center", behavior: "smooth" });
    // Once right away (next frame) and again after the smooth scroll settles
    const frame = requestAnimationFrame(measure);
    const timer = setTimeout(measure, 350);
    window.addEventListener("resize", measure);
    window.addEventListener("scroll", measure, true);
    return () => {
      cancelAnimationFrame(frame);
      clearTimeout(timer);
      window.removeEventListener("resize", measure);
      window.removeEventListener("scroll", measure, true);
    };
  }, [step, measure]);

  const go = useCallback((next: number) => {
    if (next >= TARGETS.length) {
      write({ step: 0, done: true });
      setStep(null);
      return;
    }
    write({ step: next, done: false });
    setStep(next);
  }, []);

  const skip = useCallback(() => {
    write({ step: 0, done: true });
    setStep(null);
  }, []);

  useEffect(() => {
    if (step === null) return;
    const onKey = (event: KeyboardEvent) => {
      if (event.key === "Escape") skip();
      if (event.key === "ArrowRight") go(step + 1);
      if (event.key === "ArrowLeft" && step > 0) go(step - 1);
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [step, go, skip]);

  const restart = (
    <button
      type="button"
      onClick={() => go(0)}
      className="text-[13px] text-muted underline-offset-4 hover:text-foreground hover:underline"
    >
      {restartLabel}
    </button>
  );
  if (step === null) return restart;

  const content = m.steps[step];
  const width = typeof window === "undefined" ? 1024 : window.innerWidth;
  const height = typeof window === "undefined" ? 768 : window.innerHeight;
  const hole = rect
    ? { x: rect.left - PAD, y: rect.top - PAD, w: rect.width + PAD * 2, h: rect.height + PAD * 2 }
    : null;
  // The card goes below the highlighted element if it fits, otherwise above; centred when there is none
  const cardWidth = Math.min(340, width - 32);
  const below = hole ? hole.y + hole.h + 12 + 200 < height : true;
  const cardStyle = hole
    ? {
        left: Math.max(16, Math.min(hole.x, width - cardWidth - 16)),
        top: below ? hole.y + hole.h + 12 : undefined,
        bottom: below ? undefined : height - hole.y + 12,
        width: cardWidth,
      }
    : { left: (width - cardWidth) / 2, top: height / 3, width: cardWidth };
  // The dimmed layer with a hole: clicks inside the hole reach what it shows
  const clip = hole
    ? `path(evenodd, "M0 0 H${width} V${height} H0 Z M${hole.x} ${hole.y} h${hole.w} v${hole.h} h${-hole.w} Z")`
    : undefined;

  return (
    <>
      {restart}
      {createPortal(
        <div className="fixed inset-0 z-[60]" role="dialog" aria-modal="true" aria-labelledby="tour-title">
          <div
            className="absolute inset-0 bg-black/60 backdrop-blur-[3px] transition-[clip-path] duration-300"
            style={{ clipPath: clip }}
            onClick={skip}
          />
          {hole && (
            <div
              className="pointer-events-none absolute rounded-lg ring-2 ring-accent shadow-[0_0_0_4px_rgb(57_135_229/0.25)] transition-all duration-300"
              style={{ left: hole.x, top: hole.y, width: hole.w, height: hole.h }}
              aria-hidden
            />
          )}
          <div className="absolute rounded-xl border border-border bg-surface p-4 shadow-2xl" style={cardStyle}>
            <div className="flex items-start justify-between gap-3">
              <p className="font-mono text-[11px] uppercase tracking-wider text-accent">{m.progress(step + 1, TARGETS.length)}</p>
              <button type="button" onClick={skip} aria-label={m.skip} className="-m-1 rounded p-1 text-muted hover:text-foreground">
                <X className="h-4 w-4" aria-hidden />
              </button>
            </div>
            <h2 id="tour-title" className="mt-1.5 text-[15px] font-semibold">
              {content.title}
            </h2>
            <p className="mt-1 text-[13px] leading-relaxed text-muted">{content.text}</p>
            <div className="mt-4 flex items-center justify-between gap-2">
              <button type="button" onClick={skip} className="text-[13px] text-muted hover:text-foreground">
                {m.skip}
              </button>
              <div className="flex gap-2">
                {step > 0 && (
                  <Button type="button" variant="ghost" size="sm" onClick={() => go(step - 1)}>
                    {m.back}
                  </Button>
                )}
                <Button type="button" size="sm" onClick={() => go(step + 1)} autoFocus>
                  {step === TARGETS.length - 1 ? m.done : m.next}
                </Button>
              </div>
            </div>
          </div>
        </div>,
        document.body,
      )}
    </>
  );
}
