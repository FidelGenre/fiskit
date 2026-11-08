import "server-only";
import { redirect } from "next/navigation";
import { sessionToken } from "./session";

/**
 * Calls from the dashboard server to the backend's internal API (backend-for-frontend pattern).
 * The internal token lives only on the server; the browser never sees it. The company is never sent:
 * the backend derives it from the user's session.
 */
export function backendConfig() {
  const url = process.env.BACKEND_URL;
  const token = process.env.INTERNAL_API_TOKEN;
  if (!url || !token) {
    throw new Error("BACKEND_URL or INTERNAL_API_TOKEN is missing in .env.local");
  }
  return { url, token };
}

export async function backendFetch(path: string, init: RequestInit = {}) {
  const { url, token } = backendConfig();
  const headers = new Headers(init.headers);
  headers.set("X-Internal-Token", token);
  const session = await sessionToken();
  if (session) headers.set("X-Session-Token", session);
  return fetch(`${url}/internal/${path}`, { ...init, headers, cache: "no-store" });
}

export class BackendError extends Error {}

/** The session does not exist or expired: the user must log in again. */
export class SessionExpiredError extends BackendError {}

export async function backendJson<T>(path: string): Promise<T> {
  let response: Response;
  try {
    response = await backendFetch(path);
  } catch {
    throw new BackendError("No se pudo conectar con la API. ¿Está corriendo el backend en BACKEND_URL?");
  }
  if (response.status === 401) {
    throw new SessionExpiredError("La sesión venció");
  }
  if (!response.ok) {
    throw new BackendError(`La API respondió ${response.status}`);
  }
  return (await response.json()) as T;
}

/**
 * Message to show for an error. If the session expired it does not return: it redirects to login.
 * Called from a catch, so the redirect is not caught by that same try.
 */
export function errorMessage(e: unknown): string {
  if (e instanceof SessionExpiredError) redirect("/login?expired=1");
  return e instanceof BackendError ? e.message : "Error inesperado";
}
