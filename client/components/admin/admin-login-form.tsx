"use client";

import { useActionState } from "react";
import { startAdminSession } from "@/app/admin-actions";
import { Notice } from "@/components/auth/auth-shell";
import { Button } from "@/components/ui/button";
import { Input, Label } from "@/components/ui/input";

export function AdminLoginForm({ sessionExpired }: { sessionExpired: boolean }) {
  const [status, action, sending] = useActionState(startAdminSession, undefined);

  return (
    <form action={action} className="flex flex-col gap-4">
      {status ? (
        <Notice tone="error">{status.error}</Notice>
      ) : (
        sessionExpired && <Notice tone="info">La sesión de admin venció (dura 8 horas). Ingresá de nuevo.</Notice>
      )}
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="email">Email</Label>
        <Input id="email" name="email" type="email" autoComplete="username" required autoFocus defaultValue={status?.email} />
      </div>
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="password">Contraseña</Label>
        <Input id="password" name="password" type="password" autoComplete="current-password" required />
      </div>
      <Button type="submit" disabled={sending} className="mt-2 justify-center">
        {sending ? "Ingresando…" : "Ingresar al panel"}
      </Button>
    </form>
  );
}
