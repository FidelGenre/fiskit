"use client";

import { useId, useSyncExternalStore, type KeyboardEvent } from "react";
import { CopyButton } from "@/components/dashboard/copy-button";
import { SAMPLE_LABELS, SAMPLE_LANGUAGES, type SampleLanguage, type Samples } from "@/lib/code-samples";
import { cn } from "@/lib/utils";

const STORAGE_KEY = "fiskit-code-language";
const EVENT = "fiskit-code-language";

function stored(): SampleLanguage {
  try {
    const value = localStorage.getItem(STORAGE_KEY);
    return SAMPLE_LANGUAGES.includes(value as SampleLanguage) ? (value as SampleLanguage) : "curl";
  } catch {
    return "curl";
  }
}

/**
 * Code example with one tab per language. The choice is remembered and shared by every tab group on
 * the page: picking Python once switches all the examples.
 */
function subscribe(onChange: () => void) {
  window.addEventListener(EVENT, onChange);
  window.addEventListener("storage", onChange);
  return () => {
    window.removeEventListener(EVENT, onChange);
    window.removeEventListener("storage", onChange);
  };
}

/** Fallback when storage is blocked: the choice lasts while the page is open. */
let memory: SampleLanguage | null = null;

function save(next: SampleLanguage) {
  memory = next;
  try {
    localStorage.setItem(STORAGE_KEY, next);
  } catch {
    // Without storage, `memory` keeps the choice on this page
  }
  window.dispatchEvent(new Event(EVENT));
}

/**
 * `languages` limits the tabs (for example, only the languages with an official library). When the
 * remembered language is not among them, the first one is shown without changing the remembered choice.
 */
export function CodeTabs({
  samples,
  title,
  languages = SAMPLE_LANGUAGES,
  className,
}: {
  samples: Partial<Samples>;
  title?: string;
  languages?: readonly SampleLanguage[];
  /** Extra classes for the box, for example to stretch it to the height of its neighbour */
  className?: string;
}) {
  const remembered = useSyncExternalStore(subscribe, () => memory ?? stored(), () => "curl" as SampleLanguage);
  const options = languages.filter((option) => samples[option] !== undefined);
  const language = options.includes(remembered) ? remembered : options[0];
  const id = useId();
  const choose = save;

  function onKeyDown(event: KeyboardEvent) {
    const index = options.indexOf(language);
    if (event.key === "ArrowRight") choose(options[(index + 1) % options.length]);
    if (event.key === "ArrowLeft") choose(options[(index - 1 + options.length) % options.length]);
  }

  const code = samples[language] ?? "";
  const lines = code.split("\n");

  return (
    <div className={cn("flex flex-col overflow-hidden rounded-lg border border-border bg-surface", className)}>
      <div className="flex items-center justify-between gap-2 border-b border-border pl-2 pr-1">
        <div role="tablist" aria-label={title} className="flex min-w-0 overflow-x-auto" onKeyDown={onKeyDown}>
          {options.map((option) => (
            <button
              key={option}
              type="button"
              role="tab"
              id={`${id}-${option}`}
              aria-selected={option === language}
              aria-controls={`${id}-panel`}
              tabIndex={option === language ? 0 : -1}
              onClick={() => choose(option)}
              className={cn(
                "-mb-px whitespace-nowrap border-b-2 px-3 py-2.5 text-[13px] font-medium transition-colors",
                option === language ? "border-accent text-foreground" : "border-transparent text-muted hover:text-foreground",
              )}
            >
              {SAMPLE_LABELS[option]}
            </button>
          ))}
        </div>
        <CopyButton value={code} />
      </div>
      <div
        role="tabpanel"
        id={`${id}-panel`}
        aria-labelledby={`${id}-${language}`}
        className="flex-1 overflow-x-auto py-4 font-mono text-[12.5px] leading-relaxed"
      >
        <pre className="min-w-fit">
          <code>
            {lines.map((line, i) => (
              <span key={i} className="flex">
                <span className="w-10 shrink-0 select-none pr-4 text-right text-subtle/60" aria-hidden>
                  {i + 1}
                </span>
                <span className="pr-4 text-muted">{line || " "}</span>
              </span>
            ))}
          </code>
        </pre>
      </div>
    </div>
  );
}
