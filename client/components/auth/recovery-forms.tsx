"use client";

import { useActionState } from "react";
import Link from "next/link";
import { pedirRestablecimiento, restablecerContrasenia } from "@/app/auth-actions";
import { Aviso } from "@/components/auth/auth-shell";
import { Button } from "@/components/ui/button";
import { Input, Label } from "@/components/ui/input";

const CONTRASENIA_MINIMA = 10;

/** Pide el enlace para elegir otra contraseña. / Requests the password-reset link. */
export function ForgotPasswordForm() {
  const [estado, accion, enviando] = useActionState(pedirRestablecimiento, undefined);

  if (estado?.ok) {
    return (
      <div className="flex flex-col gap-4">
        <Aviso tono="info">
          Si el email tiene una cuenta, te mandamos un enlace para elegir una contraseña nueva. Vence en 1 hora.
          Revisá también la carpeta de spam.
        </Aviso>
        <Link href="/login" className="text-center text-[13px] text-foreground underline-offset-4 hover:underline">
          Volver a ingresar
        </Link>
      </div>
    );
  }

  return (
    <form action={accion} className="flex flex-col gap-4">
      {estado?.error && <Aviso tono="error">{estado.error}</Aviso>}
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="email">Email de tu cuenta</Label>
        <Input id="email" name="email" type="email" autoComplete="email" required autoFocus />
      </div>
      <Button type="submit" disabled={enviando} className="mt-2 justify-center">
        {enviando ? "Enviando…" : "Mandame el enlace"}
      </Button>
    </form>
  );
}

/** Elige la contraseña nueva con el token del enlace. / Sets the new password with the link's token. */
export function ResetPasswordForm({ token }: { token: string }) {
  const [estado, accion, enviando] = useActionState(restablecerContrasenia, undefined);
  const enlaceInvalido = estado?.campo === "token";

  return (
    <form action={accion} className="flex flex-col gap-4">
      <input type="hidden" name="token" value={token} />
      {estado?.error && (
        <Aviso tono="error">
          {estado.error}{" "}
          {enlaceInvalido && (
            <Link href="/forgot-password" className="underline underline-offset-4">
              Pedir otro enlace
            </Link>
          )}
        </Aviso>
      )}
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="password">Contraseña nueva</Label>
        <Input
          id="password"
          name="password"
          type="password"
          autoComplete="new-password"
          required
          minLength={CONTRASENIA_MINIMA}
          maxLength={128}
          autoFocus
          aria-invalid={estado?.campo === "password" ? true : undefined}
          aria-describedby="ayuda-password"
        />
        <p id="ayuda-password" className="text-[12px] text-subtle">
          Al menos {CONTRASENIA_MINIMA} caracteres. Al cambiarla se cierran todas tus sesiones abiertas.
        </p>
      </div>
      <Button type="submit" disabled={enviando} className="mt-2 justify-center">
        {enviando ? "Guardando…" : "Guardar contraseña"}
      </Button>
    </form>
  );
}
