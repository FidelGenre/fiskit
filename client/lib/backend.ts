import "server-only";
import { redirect } from "next/navigation";
import { tokenSesion } from "./session";

/**
 * Llamadas del servidor del dashboard a la API interna del backend (patrón backend-for-frontend).
 * El token interno vive solo en el servidor; el navegador nunca lo ve. La empresa no se envía: el
 * backend la deduce de la sesión del usuario.
 *
 * Calls from the dashboard server to the backend's internal API (backend-for-frontend). The internal
 * token lives only on the server. The company is never sent: the backend derives it from the session.
 */
export function configuracionBackend() {
  const url = process.env.BACKEND_URL;
  const token = process.env.INTERNAL_API_TOKEN;
  if (!url || !token) {
    throw new Error("Faltan BACKEND_URL o INTERNAL_API_TOKEN en .env.local");
  }
  return { url, token };
}

export async function backendFetch(ruta: string, init: RequestInit = {}) {
  const { url, token } = configuracionBackend();
  const headers = new Headers(init.headers);
  headers.set("X-Internal-Token", token);
  const sesion = await tokenSesion();
  if (sesion) headers.set("X-Session-Token", sesion);
  return fetch(`${url}/internal/${ruta}`, { ...init, headers, cache: "no-store" });
}

export class BackendError extends Error {}

/** La sesión no existe o venció: hay que volver a iniciar sesión. */
export class SesionVencidaError extends BackendError {}

export async function backendJson<T>(ruta: string): Promise<T> {
  let respuesta: Response;
  try {
    respuesta = await backendFetch(ruta);
  } catch {
    throw new BackendError("No se pudo conectar con la API. ¿Está corriendo el backend en BACKEND_URL?");
  }
  if (respuesta.status === 401) {
    throw new SesionVencidaError("La sesión venció");
  }
  if (!respuesta.ok) {
    throw new BackendError(`La API respondió ${respuesta.status}`);
  }
  return (await respuesta.json()) as T;
}

/**
 * Texto para mostrar ante un error. Si la sesión venció no vuelve: redirige al login.
 * Se llama desde un catch, así el redirect no queda atrapado por ese mismo try.
 *
 * Message to display for an error. If the session expired it does not return: it redirects to login.
 */
export function mensajeError(e: unknown): string {
  if (e instanceof SesionVencidaError) redirect("/login?expired=1");
  return e instanceof BackendError ? e.message : "Error inesperado";
}
