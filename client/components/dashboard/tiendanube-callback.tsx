"use client";

import { useEffect, useRef, useState } from "react";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { Loader2, Store, XCircle } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import { useMessages } from "@/components/i18n/i18n-provider";
import type { ApiError } from "@/lib/types";

/**
 * Finishes the installation of the Tiendanube app. Started from the dashboard it carries a signed state
 * and connects right away. Installed from the Tiendanube app market it has no state, so the person
 * confirms first: a link with someone else's code must never connect a store silently.
 */
export function TiendanubeCallback({ companyName }: { companyName: string }) {
  const { t } = useMessages();
  const m = t.integrations.tiendanube;
  const params = useSearchParams();
  const router = useRouter();
  const code = params.get("code");
  const state = params.get("state");
  const [error, setError] = useState<string | null>(() => (code ? null : params.get("error") ?? m.callbackError));
  const [confirmed, setConfirmed] = useState(Boolean(state));
  const started = useRef(false);

  useEffect(() => {
    // The code works only once: never send it twice (React runs effects twice in development)
    if (started.current || !code || !confirmed) return;
    started.current = true;
    fetch("/api/internal/integrations/tiendanube/connect", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ code, state }),
    })
      .then(async (response) => {
        if (response.ok) {
          router.replace("/dashboard/integrations");
          return;
        }
        setError(((await response.json()) as ApiError).error.message);
      })
      .catch(() => setError(t.common.serverUnreachableShort));
  }, [code, state, confirmed, router, t.common.serverUnreachableShort]);

  return (
    <Card className="mx-auto mt-10 flex max-w-md flex-col items-center gap-3 px-6 py-10 text-center">
      {error ? (
        <>
          <XCircle className="h-6 w-6 text-critical" aria-hidden />
          <p className="text-sm font-medium">{m.callbackError}</p>
          <p className="text-[13px] text-muted">{error}</p>
          <Link href="/dashboard/integrations" className="mt-2 text-sm font-medium text-foreground underline-offset-4 hover:underline">
            {m.back}
          </Link>
        </>
      ) : !confirmed ? (
        <>
          <Store className="h-6 w-6 text-muted" aria-hidden />
          <p className="text-sm font-medium">{m.confirmTitle}</p>
          <p className="text-[13px] text-muted">{m.confirmText(companyName)}</p>
          <div className="mt-2 flex flex-wrap justify-center gap-2">
            <Button type="button" onClick={() => setConfirmed(true)}>
              {m.confirm}
            </Button>
            <Link href="/dashboard/integrations" className="inline-flex h-9 items-center px-3 text-sm text-muted hover:text-foreground">
              {t.common.cancel}
            </Link>
          </div>
        </>
      ) : (
        <>
          <Loader2 className="h-6 w-6 animate-spin text-muted" aria-hidden />
          <p className="text-sm text-muted">{m.callbackWorking}</p>
        </>
      )}
    </Card>
  );
}
