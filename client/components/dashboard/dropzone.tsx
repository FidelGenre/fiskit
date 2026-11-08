"use client";

import { useId, useRef, useState, type DragEvent } from "react";
import { FileCheck2, UploadCloud, X } from "lucide-react";
import { cn } from "@/lib/utils";
import { useMessages } from "@/components/i18n/i18n-provider";

const MAX_SIZE = 64 * 1024;

/** A real drag-and-drop zone that also opens the file picker with a click or the keyboard. */
export function Dropzone({
  label,
  help,
  extensions,
  file,
  error,
  onFileChange,
}: {
  label: string;
  help: string;
  extensions: string[];
  file: File | null;
  error?: string | null;
  onFileChange: (file: File | null, error: string | null) => void;
}) {
  const id = useId();
  const input = useRef<HTMLInputElement>(null);
  const [dragging, setDragging] = useState(false);
  const { t } = useMessages();

  function choose(chosen: File | undefined) {
    if (!chosen) return;
    const extension = chosen.name.slice(chosen.name.lastIndexOf(".")).toLowerCase();
    if (!extensions.includes(extension)) {
      onFileChange(null, t.common.fileFormat(extensions.join(", ")));
    } else if (chosen.size > MAX_SIZE) {
      onFileChange(null, t.common.fileTooLarge);
    } else {
      onFileChange(chosen, null);
    }
  }

  function drop(event: DragEvent) {
    event.preventDefault();
    setDragging(false);
    choose(event.dataTransfer.files[0]);
  }

  return (
    <div>
      <p className="mb-2 text-[13px] font-medium" id={`${id}-label`}>
        {label}
      </p>
      {file ? (
        <div className="flex items-center gap-3 rounded-lg border border-border bg-surface-raised px-4 py-3">
          <FileCheck2 className="h-5 w-5 shrink-0 text-good" aria-hidden />
          <div className="min-w-0 flex-1">
            <p className="truncate font-mono text-[13px]">{file.name}</p>
            <p className="text-xs text-subtle">{(file.size / 1024).toFixed(1)} KB</p>
          </div>
          <button
            type="button"
            onClick={() => onFileChange(null, null)}
            className="rounded-md p-1.5 text-subtle transition-colors hover:bg-surface hover:text-foreground"
            aria-label={t.dashboard.dropzone.remove(file.name)}
          >
            <X className="h-4 w-4" />
          </button>
        </div>
      ) : (
        <div
          role="button"
          tabIndex={0}
          aria-labelledby={`${id}-label`}
          aria-describedby={`${id}-help`}
          onClick={() => input.current?.click()}
          onKeyDown={(e) => (e.key === "Enter" || e.key === " ") && input.current?.click()}
          onDragOver={(e) => {
            e.preventDefault();
            setDragging(true);
          }}
          onDragLeave={() => setDragging(false)}
          onDrop={drop}
          className={cn(
            "group flex cursor-pointer flex-col items-center justify-center gap-2 rounded-lg border border-dashed px-4 py-8 text-center transition-all",
            "focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent/40",
            dragging
              ? "border-accent bg-accent/[0.07]"
              : error
                ? "border-critical/60 bg-critical/[0.04]"
                : "border-border-strong bg-background/40 hover:border-subtle hover:bg-surface",
          )}
        >
          <div className="grid h-9 w-9 place-items-center rounded-full border border-border bg-surface-raised transition-transform group-hover:-translate-y-0.5">
            <UploadCloud className={cn("h-4 w-4", dragging ? "text-accent" : "text-muted")} aria-hidden />
          </div>
          <p className="text-sm">
            <span className="font-medium text-foreground">{t.dashboard.dropzone.drag}</span>
            <span className="text-muted">{t.dashboard.dropzone.orClick}</span>
          </p>
          <p className="text-xs text-subtle" id={`${id}-help`}>
            {help}
          </p>
        </div>
      )}
      {error && <p className="mt-1.5 text-xs text-critical">{error}</p>}
      <input
        ref={input}
        type="file"
        accept={extensions.join(",")}
        className="hidden"
        onChange={(e) => {
          choose(e.target.files?.[0]);
          e.target.value = "";
        }}
      />
    </div>
  );
}
