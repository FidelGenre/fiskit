"use client";

import { useActionState } from "react";
import { iniciarSesionAdmin } from "@/app/admin-actions";
import { Aviso } from "@/components/auth/auth-shell";
import { Button } from "@/components/ui/button";
import { Input, Label } from "@/components/ui/input";

export function AdminLoginForm({ sesionVencida }: { sesionVencida: boolean }) {
  const [estado, accion, enviando] = useActionState(iniciarSesionAdmin, undefined);

  return (
    <form action={accion} className="flex flex-col gap-4">
      {estado ? (
        <Aviso tono="error">{estado.error}</Aviso>
      ) : (
        sesionVencida && <Aviso tono="info">La sesión de admin venció (dura 8 horas). Ingresá de nuevo.</Aviso>
      )}
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="email">Email</Label>
        <Input id="email" name="email" type="email" autoComplete="username" required autoFocus defaultValue={estado?.email} />
      </div>
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="password">Contraseña</Label>
        <Input id="password" name="password" type="password" autoComplete="current-password" required />
      </div>
      <Button type="submit" disabled={enviando} className="mt-2 justify-center">
        {enviando ? "Ingresando…" : "Ingresar al panel"}
      </Button>
    </form>
  );
}
