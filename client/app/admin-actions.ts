"use server";

import { refresh } from "next/cache";
import { redirect } from "next/navigation";
import { adminFetch } from "@/lib/admin";
import { clientIp } from "@/lib/client-ip";
import { deleteAdminSession, saveAdminSession } from "@/lib/session";
import type { AdminSessionResponse, ApiError } from "@/lib/types";

/**
 * Actions of the /admin panel. Each one goes through the backend, which validates the admin session and
 * audits every change.
 */
export type AdminFormState = { error: string; field?: string; email?: string } | undefined;

export async function startAdminSession(_previous: AdminFormState, data: FormData): Promise<AdminFormState> {
  const email = text(data, "email");
  let response: Response;
  try {
    response = await adminFetch("auth/login", {
      method: "POST",
      headers: { "content-type": "application/json", "x-client-ip": await clientIp() },
      body: JSON.stringify({ email, password: text(data, "password") }),
    });
  } catch {
    return { error: "No se pudo conectar con el servidor.", email };
  }
  if (!response.ok) return { ...(await errorOf(response)), email };
  const session = (await response.json()) as AdminSessionResponse;
  await saveAdminSession(session.session_token, session.expires_at);
  redirect("/admin");
}

export async function closeAdminSession() {
  try {
    await adminFetch("auth/logout", { method: "POST" });
  } catch {
    // Best effort: the cookie is deleted anyway
  }
  await deleteAdminSession();
  redirect("/admin/login");
}

export async function suspendCompany(_previous: AdminFormState, data: FormData): Promise<AdminFormState> {
  return changeStatus(text(data, "id"), "suspend", { reason: text(data, "reason") });
}

export async function reactivateCompany(_previous: AdminFormState, data: FormData): Promise<AdminFormState> {
  return changeStatus(text(data, "id"), "reactivate", undefined);
}

async function changeStatus(id: string, action: "suspend" | "reactivate", body: object | undefined) {
  // The id goes into the path: only a UUID is accepted
  if (!/^[0-9a-f-]{36}$/.test(id)) return { error: "Empresa inválida" };
  let response: Response;
  try {
    response = await adminFetch(`companies/${id}/${action}`, {
      method: "POST",
      headers: body ? { "content-type": "application/json" } : undefined,
      body: body ? JSON.stringify(body) : undefined,
    });
  } catch {
    return { error: "No se pudo conectar con el servidor." };
  }
  if (response.status === 401) redirect("/admin/login?expired=1");
  if (!response.ok) return errorOf(response);
  // Re-renders the list with the new state
  refresh();
  return undefined;
}

async function errorOf(response: Response) {
  const error = ((await response.json().catch(() => null)) as ApiError | null)?.error;
  return { error: error?.message ?? `El servidor respondió ${response.status}`, field: error?.param };
}

function text(data: FormData, field: string) {
  const value = data.get(field);
  return typeof value === "string" ? value : "";
}
