"use client";

import { useActionState } from "react";
import Link from "next/link";
import { requestReset, resetPassword } from "@/app/auth-actions";
import { Notice } from "@/components/auth/auth-shell";
import { Button } from "@/components/ui/button";
import { Input, Label } from "@/components/ui/input";

const MIN_PASSWORD = 10;

/** Requests the password-reset link. */
export function ForgotPasswordForm() {
  const [status, action, sending] = useActionState(requestReset, undefined);

  if (status?.ok) {
    return (
      <div className="flex flex-col gap-4">
        <Notice tone="info">
          Si el email tiene una cuenta, te mandamos un enlace para elegir una contraseña nueva. Vence en 1 hora.
          Revisá también la carpeta de spam.
        </Notice>
        <Link href="/login" className="text-center text-[13px] text-foreground underline-offset-4 hover:underline">
          Volver a ingresar
        </Link>
      </div>
    );
  }

  return (
    <form action={action} className="flex flex-col gap-4">
      {status?.error && <Notice tone="error">{status.error}</Notice>}
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="email">Email de tu cuenta</Label>
        <Input id="email" name="email" type="email" autoComplete="email" required autoFocus />
      </div>
      <Button type="submit" disabled={sending} className="mt-2 justify-center">
        {sending ? "Enviando…" : "Mandame el enlace"}
      </Button>
    </form>
  );
}

/** Sets the new password with the link's token. */
export function ResetPasswordForm({ token }: { token: string }) {
  const [status, action, sending] = useActionState(resetPassword, undefined);
  const invalidLink = status?.field === "token";

  return (
    <form action={action} className="flex flex-col gap-4">
      <input type="hidden" name="token" value={token} />
      {status?.error && (
        <Notice tone="error">
          {status.error}{" "}
          {invalidLink && (
            <Link href="/forgot-password" className="underline underline-offset-4">
              Pedir otro enlace
            </Link>
          )}
        </Notice>
      )}
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="password">Contraseña nueva</Label>
        <Input
          id="password"
          name="password"
          type="password"
          autoComplete="new-password"
          required
          minLength={MIN_PASSWORD}
          maxLength={128}
          autoFocus
          aria-invalid={status?.field === "password" ? true : undefined}
          aria-describedby="ayuda-password"
        />
        <p id="ayuda-password" className="text-[12px] text-subtle">
          Al menos {MIN_PASSWORD} caracteres. Al cambiarla se cierran todas tus sesiones abiertas.
        </p>
      </div>
      <Button type="submit" disabled={sending} className="mt-2 justify-center">
        {sending ? "Guardando…" : "Guardar contraseña"}
      </Button>
    </form>
  );
}
