"use client";

import { useEffect, useState } from "react";
import { ChevronDown, Eye, EyeOff, KeyRound, Loader2, Plus, ShieldAlert } from "lucide-react";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import { CopyButton } from "@/components/dashboard/copy-button";
import type { ApiError, ApiKey, Environment } from "@/lib/types";
import { cn, formatDate, formatDateTime } from "@/lib/utils";
import { useMessages } from "@/components/i18n/i18n-provider";

/**
 * The keys of the environment chosen at the top of the dashboard. Revoked keys no longer work, so they are
 * folded away under a toggle.
 */
export function KeysManager({ environment, initial }: { environment: Environment; initial: ApiKey[] }) {
  const [showRevoked, setShowRevoked] = useState(false);
  const [keys, setKeys] = useState<ApiKey[]>(initial);
  const [error, setError] = useState<string | null>(null);
  const [creating, setCreating] = useState<Environment | null>(null);
  const [newKey, setNewKey] = useState<ApiKey | null>(null);
  const { t } = useMessages();

  /** Called only after an action: the server does the initial load. */
  async function load() {
    const response = await fetch("/api/internal/api-keys");
    if (!response.ok) {
      setError(((await response.json()) as ApiError).error?.message ?? t.keys.loadError);
      return;
    }
    setError(null);
    setKeys(await response.json());
  }

  async function create(environment: Environment) {
    setCreating(environment);
    try {
      const response = await fetch("/api/internal/api-keys", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        // The name is sent so the default one is in the person's language
        body: JSON.stringify({ environment: environment, name: t.keys.defaultName(environment === "live") }),
      });
      const body = await response.json();
      if (!response.ok) {
        setError((body as ApiError).error.message);
        return;
      }
      setNewKey(body as ApiKey);
      await load();
    } finally {
      setCreating(null);
    }
  }

  async function revoke(id: string) {
    await fetch(`/api/internal/api-keys/${id}/revoke`, { method: "POST" });
    if (newKey?.id === id) setNewKey(null);
    await load();
  }

  const { title, description } = t.keys.sections[environment];
  const ofEnvironment = keys.filter((k) => k.environment === environment);
  const active = ofEnvironment.filter((k) => k.revoked_at === null);
  const revoked = ofEnvironment.filter((k) => k.revoked_at !== null);

  return (
    <div className="flex flex-col gap-6">
      {error && (
        <p role="alert" className="rounded-md border border-critical/40 bg-critical/10 px-4 py-2.5 text-sm">
          {error}
        </p>
      )}
      <Card key={environment}>
        <div className="flex flex-col gap-3 border-b border-border p-5 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <div className="flex items-center gap-2">
              <h2 className="text-sm font-medium">{title}</h2>
              <Badge tone={environment === "test" ? "warning" : "good"}>{environment === "test" ? t.common.test : t.common.production}</Badge>
            </div>
            <p className="mt-1 text-[13px] text-muted">{description}</p>
          </div>
          <Button variant="secondary" size="sm" onClick={() => create(environment)} disabled={creating !== null}>
            {creating === environment ? <Loader2 className="h-3.5 w-3.5 animate-spin" /> : <Plus className="h-3.5 w-3.5" />}
            {t.keys.create}
          </Button>
        </div>

        {newKey?.environment === environment && newKey.secret && <NewSecret apiKey={newKey} onClose={() => setNewKey(null)} />}

        {active.length === 0 ? (
          <div className="flex flex-col items-center gap-2 px-5 py-10 text-center">
            <KeyRound className="h-5 w-5 text-subtle" aria-hidden />
            <p className="text-sm text-muted">{t.keys.empty(environment === "live")}</p>
          </div>
        ) : (
          <ul className="divide-y divide-border">
            {active.map((key) => (
              <KeyRow key={key.id} apiKey={key} onRevoke={() => revoke(key.id)} />
            ))}
          </ul>
        )}

        {revoked.length > 0 && (
          <div className="border-t border-border">
            <button
              type="button"
              aria-expanded={showRevoked}
              onClick={() => setShowRevoked((v) => !v)}
              className="flex w-full items-center gap-1.5 px-5 py-3 text-left text-[13px] text-muted hover:text-foreground"
            >
              <ChevronDown className={cn("h-3.5 w-3.5 transition-transform", showRevoked && "rotate-180")} aria-hidden />
              {showRevoked ? t.keys.hideRevoked : t.keys.showRevoked(revoked.length)}
            </button>
            {showRevoked && (
              <ul className="divide-y divide-border border-t border-border">
                {revoked.map((key) => (
                  <KeyRow key={key.id} apiKey={key} onRevoke={() => revoke(key.id)} />
                ))}
              </ul>
            )}
          </div>
        )}
      </Card>
    </div>
  );
}

/** The only time the secret is visible: hidden by default, with reveal and copy. */
function NewSecret({ apiKey, onClose }: { apiKey: ApiKey; onClose: () => void }) {
  const [visible, setVisible] = useState(false);
  const { t } = useMessages();
  const secret = apiKey.secret ?? "";
  const hidden = `${secret.slice(0, 8)}${"•".repeat(Math.max(secret.length - 8, 0))}`;
  return (
    <div className="border-b border-border bg-accent/[0.06] p-5">
      <div className="flex items-start gap-2.5">
        <ShieldAlert className="mt-0.5 h-4 w-4 shrink-0 text-accent" aria-hidden />
        <div className="min-w-0 flex-1">
          <p className="text-sm font-medium">{t.keys.copyNow}</p>
          <p className="mt-0.5 text-[13px] text-muted">
            {t.keys.copyNowHelp}
          </p>
          <div className="mt-3 flex items-center gap-1 rounded-md border border-border bg-background py-1 pl-3 pr-1">
            <code className="min-w-0 flex-1 truncate font-mono text-[13px]" aria-label="API key">
              {visible ? secret : hidden}
            </code>
            <Button
              variant="ghost"
              size="icon"
              aria-label={visible ? t.keys.hideKey : t.keys.revealKey}
              title={visible ? t.keys.hide : t.keys.reveal}
              onClick={() => setVisible((v) => !v)}
            >
              {visible ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
            </Button>
            <CopyButton value={secret} label={t.keys.copyKey} />
          </div>
          <Button variant="ghost" size="sm" className="mt-2 -ml-3" onClick={onClose}>
            {t.keys.saved}
          </Button>
        </div>
      </div>
    </div>
  );
}

function KeyRow({ apiKey, onRevoke }: { apiKey: ApiKey; onRevoke: () => void }) {
  const [confirming, setConfirming] = useState(false);
  const { locale, t } = useMessages();
  const revoked = apiKey.revoked_at !== null;

  useEffect(() => {
    if (!confirming) return;
    const timer = setTimeout(() => setConfirming(false), 3000);
    return () => clearTimeout(timer);
  }, [confirming]);

  return (
    <li className={cn("grid grid-cols-1 gap-3 px-5 py-4 sm:grid-cols-[1fr_auto] sm:items-center", revoked && "opacity-60")}>
      <div className="min-w-0">
        <div className="flex flex-wrap items-center gap-2">
          <p className="text-sm font-medium">{apiKey.name}</p>
          {revoked ? <Badge tone="critical">{t.keys.revoked}</Badge> : <Badge tone="good">{t.keys.active}</Badge>}
        </div>
        <p className="mt-1.5 font-mono text-[13px] text-muted">
          {apiKey.prefix}
          <span className="text-subtle">{"•".repeat(16)}</span>
        </p>
        <p className="mt-1 text-xs text-subtle">
          {t.keys.created(formatDate(apiKey.created_at, locale))} ·{" "}
          {t.keys.lastUsed(apiKey.last_used_at ? formatDateTime(apiKey.last_used_at, locale) : t.common.never)}
        </p>
      </div>
      {!revoked && (
        <Button
          variant={confirming ? "danger" : "ghost"}
          size="sm"
          onClick={() => (confirming ? onRevoke() : setConfirming(true))}
        >
          {confirming ? t.keys.confirmRevoke : t.keys.revoke}
        </Button>
      )}
    </li>
  );
}
