"use client";

import { useEffect, useRef, useState } from "react";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { Loader2, XCircle } from "lucide-react";
import { Card } from "@/components/ui/card";
import { useMessages } from "@/components/i18n/i18n-provider";
import type { ApiError } from "@/lib/types";

/** Finishes the Mercado Pago authorization and goes back to the integrations page. */
export function MercadoPagoCallback() {
  const { t } = useMessages();
  const m = t.integrations.mercadopago;
  const params = useSearchParams();
  const router = useRouter();
  const code = params.get("code");
  const state = params.get("state");
  // Without code, Mercado Pago sent back an error (for example the person cancelled)
  const [error, setError] = useState<string | null>(() =>
    code && state ? null : params.get("error_description") ?? params.get("error") ?? m.callbackError,
  );
  const started = useRef(false);

  useEffect(() => {
    // The code works only once: never send it twice (React runs effects twice in development)
    if (started.current || !code || !state) return;
    started.current = true;
    fetch("/api/internal/integrations/mercadopago/connect", {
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
  }, [code, state, router, t.common.serverUnreachableShort]);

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
      ) : (
        <>
          <Loader2 className="h-6 w-6 animate-spin text-muted" aria-hidden />
          <p className="text-sm text-muted">{m.callbackWorking}</p>
        </>
      )}
    </Card>
  );
}
