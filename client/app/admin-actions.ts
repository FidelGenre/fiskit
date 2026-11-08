"use server";

import { refresh } from "next/cache";
import { redirect } from "next/navigation";
import { adminFetch } from "@/lib/admin";
import { ipCliente } from "@/lib/client-ip";
import { borrarSesionAdmin, guardarSesionAdmin } from "@/lib/session";
import type { AdminSessionResponse, ApiError } from "@/lib/types";

/**
 * Acciones del panel /admin. Cada una pasa por el backend, que valida la sesión de admin y registra
 * en la auditoría lo que cambia.
 *
 * Actions of the /admin panel. The backend validates the admin session and audits every change.
 */
export type EstadoAdmin = { error: string; campo?: string; email?: string } | undefined;

export async function iniciarSesionAdmin(_previo: EstadoAdmin, datos: FormData): Promise<EstadoAdmin> {
  const email = texto(datos, "email");
  let respuesta: Response;
  try {
    respuesta = await adminFetch("auth/login", {
      method: "POST",
      headers: { "content-type": "application/json", "x-client-ip": await ipCliente() },
      body: JSON.stringify({ email, password: texto(datos, "password") }),
    });
  } catch {
    return { error: "No se pudo conectar con el servidor.", email };
  }
  if (!respuesta.ok) return { ...(await errorDe(respuesta)), email };
  const sesion = (await respuesta.json()) as AdminSessionResponse;
  await guardarSesionAdmin(sesion.session_token, sesion.expires_at);
  redirect("/admin");
}

export async function cerrarSesionAdmin() {
  try {
    await adminFetch("auth/logout", { method: "POST" });
  } catch {
    // Best effort: la cookie se borra igual / the cookie is deleted anyway
  }
  await borrarSesionAdmin();
  redirect("/admin/login");
}

export async function suspenderEmpresa(_previo: EstadoAdmin, datos: FormData): Promise<EstadoAdmin> {
  return cambiarEstado(texto(datos, "id"), "suspend", { reason: texto(datos, "reason") });
}

export async function reactivarEmpresa(_previo: EstadoAdmin, datos: FormData): Promise<EstadoAdmin> {
  return cambiarEstado(texto(datos, "id"), "reactivate", undefined);
}

async function cambiarEstado(id: string, accion: "suspend" | "reactivate", cuerpo: object | undefined) {
  // El id va en la ruta: solo se acepta un UUID / The id goes into the path: only a UUID is accepted
  if (!/^[0-9a-f-]{36}$/.test(id)) return { error: "Empresa inválida" };
  let respuesta: Response;
  try {
    respuesta = await adminFetch(`companies/${id}/${accion}`, {
      method: "POST",
      headers: cuerpo ? { "content-type": "application/json" } : undefined,
      body: cuerpo ? JSON.stringify(cuerpo) : undefined,
    });
  } catch {
    return { error: "No se pudo conectar con el servidor." };
  }
  if (respuesta.status === 401) redirect("/admin/login?expired=1");
  if (!respuesta.ok) return errorDe(respuesta);
  // Vuelve a pedir la lista con el estado nuevo / Re-renders the list with the new state
  refresh();
  return undefined;
}

async function errorDe(respuesta: Response) {
  const error = ((await respuesta.json().catch(() => null)) as ApiError | null)?.error;
  return { error: error?.message ?? `El servidor respondió ${respuesta.status}`, campo: error?.param };
}

function texto(datos: FormData, campo: string) {
  const valor = datos.get(campo);
  return typeof valor === "string" ? valor : "";
}
