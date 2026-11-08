"use client";

import { useActionState } from "react";
import Link from "next/link";
import { startSession } from "@/app/auth-actions";
import { Notice } from "@/components/auth/auth-shell";
import { Button } from "@/components/ui/button";
import { Input, Label } from "@/components/ui/input";

export function LoginForm({
  destination,
  sessionExpired,
  passwordChanged,
}: {
  destination?: string;
  sessionExpired: boolean;
  passwordChanged: boolean;
}) {
  const [status, action, sending] = useActionState(startSession, undefined);

  return (
    <form action={action} className="flex flex-col gap-4">
      <input type="hidden" name="next" value={destination ?? ""} />
      {status ? (
        <Notice tone="error">{status.error}</Notice>
      ) : (
        <>
          {sessionExpired && <Notice tone="info">Tu sesión venció. Ingresá de nuevo para continuar.</Notice>}
          {passwordChanged && <Notice tone="info">Listo, ya podés ingresar con tu contraseña nueva.</Notice>}
        </>
      )}
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="email">Email</Label>
        <Input
          id="email"
          name="email"
          type="email"
          autoComplete="email"
          required
          autoFocus
          defaultValue={status?.values.email}
        />
      </div>
      <div className="flex flex-col gap-1.5">
        <div className="flex items-baseline justify-between">
          <Label htmlFor="password">Contraseña</Label>
          <Link href="/forgot-password" className="text-[12px] text-muted underline-offset-4 hover:text-foreground hover:underline">
            ¿Olvidaste tu contraseña?
          </Link>
        </div>
        <Input id="password" name="password" type="password" autoComplete="current-password" required />
      </div>
      <Button type="submit" disabled={sending} className="mt-2 justify-center">
        {sending ? "Ingresando…" : "Ingresar"}
      </Button>
    </form>
  );
}
