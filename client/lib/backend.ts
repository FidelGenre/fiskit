import "server-only";
import { redirect } from "next/navigation";
import { requestLocale, requestMessages } from "./i18n/request";
import type { Messages } from "./i18n/messages";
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

/** Headers for every backend call: the internal token and the language for the backend's messages. */
export async function backendHeaders(init?: HeadersInit) {
  const { token } = backendConfig();
  const headers = new Headers(init);
  headers.set("X-Internal-Token", token);
  headers.set("Accept-Language", await requestLocale());
  return headers;
}

export async function backendFetch(path: string, init: RequestInit = {}) {
  const { url } = backendConfig();
  const headers = await backendHeaders(init.headers);
  const session = await sessionToken();
  if (session) headers.set("X-Session-Token", session);
  return fetch(`${url}/internal/${path}`, { ...init, headers, cache: "no-store" });
}

export class BackendError extends Error {}

/** The session does not exist or expired: the user must log in again. */
export class SessionExpiredError extends BackendError {}

export async function backendJson<T>(path: string): Promise<T> {
  const t = await requestMessages();
  let response: Response;
  try {
    response = await backendFetch(path);
  } catch {
    throw new BackendError(t.common.backendUnreachable);
  }
  if (response.status === 401) {
    throw new SessionExpiredError(t.common.sessionExpired);
  }
  if (!response.ok) {
    throw new BackendError(t.common.backendResponded(response.status));
  }
  return (await response.json()) as T;
}

/**
 * Message to show for an error. If the session expired it does not return: it redirects to login.
 * Called from a catch, so the redirect is not caught by that same try.
 */
export function errorMessage(e: unknown, t: Messages): string {
  if (e instanceof SessionExpiredError) redirect("/login?expired=1");
  return e instanceof BackendError ? e.message : t.common.unexpectedError;
}
