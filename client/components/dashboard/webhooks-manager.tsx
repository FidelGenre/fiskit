"use client";

import { useState, type FormEvent } from "react";
import { Eye, EyeOff, Loader2, RefreshCw, Send } from "lucide-react";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import { Input, Label } from "@/components/ui/input";
import { CopyButton } from "@/components/dashboard/copy-button";
import { useMessages } from "@/components/i18n/i18n-provider";
import type { ApiError, Environment, WebhookDelivery, WebhookSettings } from "@/lib/types";
import { formatDateTime } from "@/lib/utils";

const TONES: Record<WebhookDelivery["status"], "good" | "neutral" | "critical"> = {
  delivered: "good",
  pending: "neutral",
  failed: "critical",
};

/** The webhook endpoint of the current environment, its secret and its latest deliveries. */
export function WebhooksManager({ environment, initial }: { environment: Environment; initial: WebhookSettings }) {
  const { t, locale } = useMessages();
  const m = t.webhooks;
  const [settings, setSettings] = useState(initial);
  const [url, setUrl] = useState(initial.endpoint?.url ?? "");
  const [busy, setBusy] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [revealed, setRevealed] = useState(false);

  async function call(action: string, path: string, method: "GET" | "POST" | "PUT", body?: unknown) {
    setBusy(action);
    setError(null);
    setNotice(null);
    try {
      const response = await fetch(`/api/internal/webhooks${path}`, {
        method,
        headers: body === undefined ? undefined : { "content-type": "application/json" },
        body: body === undefined ? undefined : JSON.stringify(body),
      });
      if (!response.ok) {
        setError(((await response.json()) as ApiError).error.message);
        return false;
      }
      if (response.status !== 202) {
        const next = (await response.json()) as WebhookSettings;
        setSettings(next);
        setUrl(next.endpoint?.url ?? "");
      }
      return true;
    } catch {
      setError(t.common.serverUnreachableShort);
      return false;
    } finally {
      setBusy(null);
    }
  }

  const refresh = () => call("refresh", `?environment=${environment}`, "GET");

  async function save(event: FormEvent) {
    event.preventDefault();
    if (await call("save", `/${environment}`, "PUT", { url })) setNotice(m.saved);
  }

  async function test() {
    if (await call("test", `/${environment}/test`, "POST")) {
      setNotice(m.testQueued);
      // The sender runs every few seconds: show the result without reloading the page
      setTimeout(() => void refresh(), 6000);
    }
  }

  async function rotate() {
    if (!window.confirm(m.rotateConfirm)) return;
    if (await call("rotate", `/${environment}/rotate-secret`, "POST")) {
      setRevealed(true);
      setNotice(m.rotated);
    }
  }

  async function remove() {
    if (!window.confirm(m.deleteConfirm)) return;
    if (await call("delete", `/${environment}/delete`, "POST")) setNotice(m.deleted);
  }

  const endpoint = settings.endpoint;
  const secret = endpoint?.secret ?? "";

  return (
    <div className="flex flex-col gap-5">
      <Card className="p-5 sm:p-6">
        <form onSubmit={save} className="flex flex-col gap-3 sm:flex-row sm:items-end" noValidate>
          <div className="min-w-0 flex-1">
            <Label htmlFor="webhook-url">{m.url}</Label>
            <Input
              id="webhook-url"
              type="url"
              inputMode="url"
              placeholder="https://tu-sistema.com/webhooks/fiskit"
              className="mt-2 font-mono text-[13px]"
              value={url}
              maxLength={500}
              onChange={(e) => setUrl(e.target.value)}
            />
          </div>
          <Button type="submit" disabled={!url.trim() || url === endpoint?.url || busy !== null}>
            {busy === "save" && <Loader2 className="h-4 w-4 animate-spin" />}
            {endpoint ? t.common.save : m.create}
          </Button>
        </form>

        {endpoint && (
          <div className="mt-5 flex flex-col gap-4 border-t border-border pt-5">
            <div>
              <p className="text-[13px] font-medium">{m.secret}</p>
              <p className="mt-1 text-[13px] text-muted">{m.secretHelp}</p>
              <div className="mt-2 flex min-w-0 items-center gap-2">
                <code className="min-w-0 flex-1 truncate rounded-md border border-border bg-background px-3 py-2 font-mono text-[12.5px]">
                  {revealed ? secret : `${secret.slice(0, 10)}${"•".repeat(24)}`}
                </code>
                <Button type="button" variant="ghost" size="icon" onClick={() => setRevealed((v) => !v)}
                  aria-label={revealed ? m.hide : m.reveal}>
                  {revealed ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                </Button>
                <CopyButton value={secret} />
              </div>
            </div>
            <div className="flex flex-wrap gap-2">
              <Button type="button" variant="secondary" size="sm" onClick={test} disabled={busy !== null}>
                {busy === "test" ? <Loader2 className="h-4 w-4 animate-spin" /> : <Send className="h-3.5 w-3.5" />}
                {m.sendTest}
              </Button>
              <Button type="button" variant="secondary" size="sm" onClick={rotate} disabled={busy !== null}>
                {busy === "rotate" && <Loader2 className="h-4 w-4 animate-spin" />}
                {m.rotate}
              </Button>
              <Button type="button" variant="danger" size="sm" onClick={remove} disabled={busy !== null}>
                {busy === "delete" && <Loader2 className="h-4 w-4 animate-spin" />}
                {m.delete}
              </Button>
            </div>
          </div>
        )}

        {(notice || error) && (
          <p className={error ? "mt-4 text-[13px] text-critical" : "mt-4 text-[13px] text-muted"} role={error ? "alert" : "status"}>
            {error ?? notice}
          </p>
        )}
      </Card>

      {endpoint && (
        <Card className="overflow-hidden">
          <div className="flex items-center justify-between border-b border-border px-5 py-3">
            <h3 className="text-[13px] font-medium">{m.deliveries}</h3>
            <Button type="button" variant="ghost" size="sm" onClick={() => void refresh()} disabled={busy !== null}>
              <RefreshCw className={busy === "refresh" ? "h-3.5 w-3.5 animate-spin" : "h-3.5 w-3.5"} />
              {m.refresh}
            </Button>
          </div>
          {settings.deliveries.length === 0 ? (
            <p className="px-5 py-8 text-center text-[13px] text-muted">{m.noDeliveries}</p>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full min-w-[640px] text-left text-[13px]">
                <thead className="border-b border-border text-xs text-subtle">
                  <tr>
                    <th className="px-5 py-2.5 font-medium">{m.columns.date}</th>
                    <th className="px-5 py-2.5 font-medium">{m.columns.event}</th>
                    <th className="px-5 py-2.5 font-medium">{m.columns.status}</th>
                    <th className="px-5 py-2.5 font-medium">{m.columns.response}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-border">
                  {settings.deliveries.map((delivery) => (
                    <tr key={delivery.id}>
                      <td className="whitespace-nowrap px-5 py-2.5 tabular-nums text-muted">{formatDateTime(delivery.created_at, locale)}</td>
                      <td className="whitespace-nowrap px-5 py-2.5 font-mono text-[12.5px]">{delivery.event_type}</td>
                      <td className="whitespace-nowrap px-5 py-2.5">
                        <Badge tone={TONES[delivery.status]}>{m.statuses[delivery.status]}</Badge>
                        {delivery.attempts > 1 && <span className="ml-2 text-xs text-subtle">{m.attempts(delivery.attempts)}</span>}
                      </td>
                      <td className="px-5 py-2.5 text-muted">
                        {delivery.last_status_code !== null && <span className="font-mono">HTTP {delivery.last_status_code}</span>}
                        {delivery.last_error && delivery.last_status_code === null && (
                          <span className="line-clamp-1 max-w-[280px] text-xs">{delivery.last_error}</span>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </Card>
      )}
    </div>
  );
}
