"use client";

import { useState, type FormEvent } from "react";
import { Download, Loader2 } from "lucide-react";
import { Input } from "@/components/ui/input";
import { useMessages } from "@/components/i18n/i18n-provider";
import type { ApiError, Environment } from "@/lib/types";

/** Early in the month the accountant asks for the previous one; later on, for the current one. */
function defaultMonth(now = new Date()) {
  const date = now.getDate() <= 10 ? new Date(now.getFullYear(), now.getMonth() - 1, 1) : now;
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, "0")}`;
}

/** Downloads a ZIP with the month's authorized vouchers as PDFs plus a spreadsheet, for the accountant. */
export function ExportMonth({ environment }: { environment: Environment }) {
  const { t } = useMessages();
  const m = t.invoices.export;
  const [month, setMonth] = useState(defaultMonth);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function download(event: FormEvent) {
    event.preventDefault();
    if (!/^\d{4}-\d{2}$/.test(month)) return;
    setBusy(true);
    setError(null);
    try {
      const response = await fetch(`/api/internal/documents/export?environment=${environment}&month=${month}`);
      if (!response.ok) {
        const body = (await response.json().catch(() => null)) as ApiError | null;
        setError(body?.error.message ?? m.failed);
        return;
      }
      const url = URL.createObjectURL(await response.blob());
      const link = document.createElement("a");
      link.href = url;
      link.download = `comprobantes-${month}.zip`;
      document.body.appendChild(link);
      link.click();
      link.remove();
      setTimeout(() => URL.revokeObjectURL(url), 10_000);
    } catch {
      setError(m.failed);
    } finally {
      setBusy(false);
    }
  }

  return (
    <form onSubmit={download} className="flex flex-col gap-1.5 sm:items-end">
      <div className="flex gap-2">
        <Input
          type="month"
          value={month}
          onChange={(event) => setMonth(event.target.value)}
          aria-label={m.month}
          title={m.month}
          className="w-[10.5rem]"
          required
        />
        <button
          type="submit"
          disabled={busy}
          className="inline-flex h-9 shrink-0 items-center gap-1.5 rounded-md border border-border bg-surface px-3 text-sm font-medium text-foreground transition-colors hover:border-border-strong disabled:opacity-60"
        >
          {busy ? <Loader2 className="h-4 w-4 animate-spin" aria-hidden /> : <Download className="h-4 w-4" aria-hidden />}
          {busy ? m.preparing : m.button}
        </button>
      </div>
      <p className={`text-xs ${error ? "text-critical" : "text-subtle"}`} role={error ? "alert" : undefined}>
        {error ?? m.help}
      </p>
    </form>
  );
}
