"use client";

import { useActionState, useState } from "react";
import { reactivateCompany, suspendCompany } from "@/app/admin-actions";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";

/**
 * Suspending asks for a reason, which is kept in the audit log. It cuts the company's access to the
 * dashboard and the API immediately.
 */
export function CompanyActions({ id, name, suspended }: { id: string; name: string; suspended: boolean }) {
  const [askingReason, setAskingReason] = useState(false);
  const [suspendState, suspend, suspending] = useActionState(suspendCompany, undefined);
  const [reactivateState, reactivate, reactivating] = useActionState(reactivateCompany, undefined);
  const error = suspendState?.error ?? reactivateState?.error;

  if (suspended) {
    return (
      <form action={reactivate} className="flex flex-col items-end gap-1">
        <input type="hidden" name="id" value={id} />
        <Button type="submit" variant="secondary" size="sm" disabled={reactivating}>
          {reactivating ? "Reactivando…" : "Reactivar"}
        </Button>
        {error && <p role="alert" className="text-[12px] text-critical">{error}</p>}
      </form>
    );
  }

  if (!askingReason) {
    return (
      <Button type="button" variant="danger" size="sm" onClick={() => setAskingReason(true)}>
        Suspender
      </Button>
    );
  }

  return (
    <form action={suspend} className="flex flex-col items-end gap-1.5">
      <input type="hidden" name="id" value={id} />
      <Input
        name="reason"
        required
        minLength={3}
        maxLength={500}
        autoFocus
        placeholder="Motivo (queda registrado)"
        aria-label={`Motivo para suspender ${name}`}
        aria-invalid={suspendState?.field === "reason" ? true : undefined}
        className="h-8 w-56 text-[13px]"
      />
      <div className="flex gap-1.5">
        <Button type="button" variant="ghost" size="sm" onClick={() => setAskingReason(false)}>
          Cancelar
        </Button>
        <Button type="submit" variant="danger" size="sm" disabled={suspending}>
          {suspending ? "Suspendiendo…" : "Confirmar"}
        </Button>
      </div>
      {error && <p role="alert" className="text-[12px] text-critical">{error}</p>}
    </form>
  );
}
