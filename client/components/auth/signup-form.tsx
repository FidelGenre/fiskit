"use client";

import { useActionState } from "react";
import { createAccount } from "@/app/auth-actions";
import { Notice } from "@/components/auth/auth-shell";
import { Button } from "@/components/ui/button";
import { Input, Label } from "@/components/ui/input";

const MIN_PASSWORD = 10;

export function SignupForm() {
  const [status, action, sending] = useActionState(createAccount, undefined);
  const invalid = (field: string) => (status?.field === field ? true : undefined);

  return (
    <form action={action} className="flex flex-col gap-4">
      {status && <Notice tone="error">{status.error}</Notice>}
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
          aria-invalid={invalid("company_name")}
          defaultValue={status?.values.company_name}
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
          aria-invalid={invalid("name")}
          defaultValue={status?.values.name}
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
          aria-invalid={invalid("email")}
          defaultValue={status?.values.email}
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
          minLength={MIN_PASSWORD}
          maxLength={128}
          aria-invalid={invalid("password")}
          aria-describedby="password-ayuda"
        />
        <p id="password-ayuda" className="text-[12px] text-subtle">
          Mínimo {MIN_PASSWORD} caracteres.
        </p>
      </div>
      <Button type="submit" disabled={sending} className="mt-2 justify-center">
        {sending ? "Creando la cuenta…" : "Crear cuenta"}
      </Button>
      <p className="text-center text-[12px] text-subtle">
        Empezás en modo test: nada de lo que hagas tiene validez fiscal hasta pasar a producción.
      </p>
    </form>
  );
}
