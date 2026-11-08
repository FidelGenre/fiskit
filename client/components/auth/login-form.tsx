"use client";

import { useActionState } from "react";
import Link from "next/link";
import { iniciarSesion } from "@/app/auth-actions";
import { Aviso } from "@/components/auth/auth-shell";
import { Button } from "@/components/ui/button";
import { Input, Label } from "@/components/ui/input";

export function LoginForm({
  destino,
  sesionVencida,
  contraseniaCambiada,
}: {
  destino?: string;
  sesionVencida: boolean;
  contraseniaCambiada: boolean;
}) {
  const [estado, accion, enviando] = useActionState(iniciarSesion, undefined);

  return (
    <form action={accion} className="flex flex-col gap-4">
      <input type="hidden" name="next" value={destino ?? ""} />
      {estado ? (
        <Aviso tono="error">{estado.error}</Aviso>
      ) : (
        <>
          {sesionVencida && <Aviso tono="info">Tu sesión venció. Ingresá de nuevo para continuar.</Aviso>}
          {contraseniaCambiada && <Aviso tono="info">Listo, ya podés ingresar con tu contraseña nueva.</Aviso>}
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
          defaultValue={estado?.valores.email}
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
      <Button type="submit" disabled={enviando} className="mt-2 justify-center">
        {enviando ? "Ingresando…" : "Ingresar"}
      </Button>
    </form>
  );
}
