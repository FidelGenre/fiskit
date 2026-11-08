import "server-only";
import { cache } from "react";
import { redirect } from "next/navigation";
import { BackendError, backendConfig, backendHeaders } from "./backend";
import { requestMessages } from "./i18n/request";
import type { Messages } from "./i18n/messages";
import { adminSessionToken } from "./session";
import type { AdminAccount } from "./types";

/**
 * Calls from the /admin panel to the backend. Like the dashboard, but with the admin session
 * (X-Admin-Session-Token) instead of a company one.
 */
export async function adminFetch(path: string, init: RequestInit = {}) {
  const { url } = backendConfig();
  const headers = await backendHeaders(init.headers);
  const session = await adminSessionToken();
  if (session) headers.set("X-Admin-Session-Token", session);
  return fetch(`${url}/internal/admin/${path}`, { ...init, headers, cache: "no-store" });
}

export class AdminSessionExpiredError extends BackendError {}

export async function adminJson<T>(path: string): Promise<T> {
  const t = await requestMessages();
  let response: Response;
  try {
    response = await adminFetch(path);
  } catch {
    throw new BackendError(t.common.backendUnreachable);
  }
  if (response.status === 401) throw new AdminSessionExpiredError(t.common.adminSessionExpired);
  if (!response.ok) throw new BackendError(t.common.backendResponded(response.status));
  return (await response.json()) as T;
}

/** Like the dashboard's errorMessage, but goes back to the admin login. Called from a catch. */
export function adminErrorMessage(e: unknown, t: Messages): string {
  if (e instanceof AdminSessionExpiredError) redirect("/admin/login?expired=1");
  return e instanceof BackendError ? e.message : t.common.unexpectedError;
}

/** The session's admin, once per request. */
export const currentAdmin = cache(async (): Promise<AdminAccount | null> => {
  try {
    return await adminJson<AdminAccount>("me");
  } catch (e) {
    adminErrorMessage(e, await requestMessages());
    return null;
  }
});
