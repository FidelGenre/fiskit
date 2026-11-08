"use client";

import { useActionState } from "react";
import { crearCuenta } from "@/app/auth-actions";
import { Aviso } from "@/components/auth/auth-shell";
import { Button } from "@/components/ui/button";
import { Input, Label } from "@/components/ui/input";

const CONTRASENIA_MINIMA = 10;

export function SignupForm() {
  const [estado, accion, enviando] = useActionState(crearCuenta, undefined);
  const invalido = (campo: string) => (estado?.campo === campo ? true : undefined);

  return (
    <form action={accion} className="flex flex-col gap-4">
      {estado && <Aviso tono="error">{estado.error}</Aviso>}
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="company_name">Empresa</Label>
        <Input
          id="company_name"
          name="company_name"
          autoComplete="organization"
          placeholder="Razón social o nombre de fantasía"
          required
          minLength={2}
          maxLength={200}
          autoFocus
          aria-invalid={invalido("company_name")}
          defaultValue={estado?.valores.company_name}
        />
      </div>
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="name">Tu nombre</Label>
        <Input
          id="name"
          name="name"
          autoComplete="name"
          required
          maxLength={100}
          aria-invalid={invalido("name")}
          defaultValue={estado?.valores.name}
        />
      </div>
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="email">Email</Label>
        <Input
          id="email"
          name="email"
          type="email"
          autoComplete="email"
          required
          aria-invalid={invalido("email")}
          defaultValue={estado?.valores.email}
        />
      </div>
      <div className="flex flex-col gap-1.5">
        <Label htmlFor="password">Contraseña</Label>
        <Input
          id="password"
          name="password"
          type="password"
          autoComplete="new-password"
          required
          minLength={CONTRASENIA_MINIMA}
          maxLength={128}
          aria-invalid={invalido("password")}
          aria-describedby="password-ayuda"
        />
        <p id="password-ayuda" className="text-[12px] text-subtle">
          Mínimo {CONTRASENIA_MINIMA} caracteres.
        </p>
      </div>
      <Button type="submit" disabled={enviando} className="mt-2 justify-center">
        {enviando ? "Creando la cuenta…" : "Crear cuenta"}
      </Button>
      <p className="text-center text-[12px] text-subtle">
        Empezás en modo test: nada de lo que hagas tiene validez fiscal hasta pasar a producción.
      </p>
    </form>
  );
}
