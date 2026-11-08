import "server-only";
import { cache } from "react";
import { redirect } from "next/navigation";
import { BackendError, configuracionBackend } from "./backend";
import { tokenSesionAdmin } from "./session";
import type { AdminAccount } from "./types";

/**
 * Llamadas del panel /admin al backend. Igual que el dashboard, pero con la sesión de admin
 * (X-Admin-Session-Token) en lugar de la de una empresa.
 *
 * Calls from the /admin panel to the backend, with the admin session instead of a company one.
 */
export async function adminFetch(ruta: string, init: RequestInit = {}) {
  const { url, token } = configuracionBackend();
  const headers = new Headers(init.headers);
  headers.set("X-Internal-Token", token);
  const sesion = await tokenSesionAdmin();
  if (sesion) headers.set("X-Admin-Session-Token", sesion);
  return fetch(`${url}/internal/admin/${ruta}`, { ...init, headers, cache: "no-store" });
}

export class SesionAdminVencidaError extends BackendError {}

export async function adminJson<T>(ruta: string): Promise<T> {
  let respuesta: Response;
  try {
    respuesta = await adminFetch(ruta);
  } catch {
    throw new BackendError("No se pudo conectar con la API. ¿Está corriendo el backend en BACKEND_URL?");
  }
  if (respuesta.status === 401) throw new SesionAdminVencidaError("La sesión de admin venció");
  if (!respuesta.ok) throw new BackendError(`La API respondió ${respuesta.status}`);
  return (await respuesta.json()) as T;
}

/** Como mensajeError del dashboard, pero vuelve al login del admin. Se llama desde un catch. */
export function mensajeErrorAdmin(e: unknown): string {
  if (e instanceof SesionAdminVencidaError) redirect("/admin/login?expired=1");
  return e instanceof BackendError ? e.message : "Error inesperado";
}

/** El admin de la sesión, una sola vez por request. / The session's admin, once per request. */
export const adminActual = cache(async (): Promise<AdminAccount | null> => {
  try {
    return await adminJson<AdminAccount>("me");
  } catch (e) {
    mensajeErrorAdmin(e);
    return null;
  }
});
