"use client";

import { useActionState, useState } from "react";
import { reactivarEmpresa, suspenderEmpresa } from "@/app/admin-actions";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";

/**
 * Suspender pide un motivo, que queda en la auditoría. Suspender corta al instante el acceso de la
 * empresa al dashboard y a la API.
 *
 * Suspending asks for a reason, kept in the audit log. It cuts the company's access immediately.
 */
export function CompanyActions({ id, nombre, suspendida }: { id: string; nombre: string; suspendida: boolean }) {
  const [pidiendoMotivo, setPidiendoMotivo] = useState(false);
  const [estadoSuspender, suspender, suspendiendo] = useActionState(suspenderEmpresa, undefined);
  const [estadoReactivar, reactivar, reactivando] = useActionState(reactivarEmpresa, undefined);
  const error = estadoSuspender?.error ?? estadoReactivar?.error;

  if (suspendida) {
    return (
      <form action={reactivar} className="flex flex-col items-end gap-1">
        <input type="hidden" name="id" value={id} />
        <Button type="submit" variant="secondary" size="sm" disabled={reactivando}>
          {reactivando ? "Reactivando…" : "Reactivar"}
        </Button>
        {error && <p role="alert" className="text-[12px] text-critical">{error}</p>}
      </form>
    );
  }

  if (!pidiendoMotivo) {
    return (
      <Button type="button" variant="danger" size="sm" onClick={() => setPidiendoMotivo(true)}>
        Suspender
      </Button>
    );
  }

  return (
    <form action={suspender} className="flex flex-col items-end gap-1.5">
      <input type="hidden" name="id" value={id} />
      <Input
        name="reason"
        required
        minLength={3}
        maxLength={500}
        autoFocus
        placeholder="Motivo (queda registrado)"
        aria-label={`Motivo para suspender ${nombre}`}
        aria-invalid={estadoSuspender?.campo === "reason" ? true : undefined}
        className="h-8 w-56 text-[13px]"
      />
      <div className="flex gap-1.5">
        <Button type="button" variant="ghost" size="sm" onClick={() => setPidiendoMotivo(false)}>
          Cancelar
        </Button>
        <Button type="submit" variant="danger" size="sm" disabled={suspendiendo}>
          {suspendiendo ? "Suspendiendo…" : "Confirmar"}
        </Button>
      </div>
      {error && <p role="alert" className="text-[12px] text-critical">{error}</p>}
    </form>
  );
}
