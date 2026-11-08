import "server-only";
import { cache } from "react";
import { redirect } from "next/navigation";
import { BackendError, backendConfig } from "./backend";
import { adminSessionToken } from "./session";
import type { AdminAccount } from "./types";

/**
 * Calls from the /admin panel to the backend. Like the dashboard, but with the admin session
 * (X-Admin-Session-Token) instead of a company one.
 */
export async function adminFetch(path: string, init: RequestInit = {}) {
  const { url, token } = backendConfig();
  const headers = new Headers(init.headers);
  headers.set("X-Internal-Token", token);
  const session = await adminSessionToken();
  if (session) headers.set("X-Admin-Session-Token", session);
  return fetch(`${url}/internal/admin/${path}`, { ...init, headers, cache: "no-store" });
}

export class AdminSessionExpiredError extends BackendError {}

export async function adminJson<T>(path: string): Promise<T> {
  let response: Response;
  try {
    response = await adminFetch(path);
  } catch {
    throw new BackendError("No se pudo conectar con la API. ¿Está corriendo el backend en BACKEND_URL?");
  }
  if (response.status === 401) throw new AdminSessionExpiredError("La sesión de admin venció");
  if (!response.ok) throw new BackendError(`La API respondió ${response.status}`);
  return (await response.json()) as T;
}

/** Like the dashboard's errorMessage, but goes back to the admin login. Called from a catch. */
export function adminErrorMessage(e: unknown): string {
  if (e instanceof AdminSessionExpiredError) redirect("/admin/login?expired=1");
  return e instanceof BackendError ? e.message : "Error inesperado";
}

/** The session's admin, once per request. */
export const currentAdmin = cache(async (): Promise<AdminAccount | null> => {
  try {
    return await adminJson<AdminAccount>("me");
  } catch (e) {
    adminErrorMessage(e);
    return null;
  }
});
