"use server";

import { redirect } from "next/navigation";
import { backendFetch } from "@/lib/backend";
import { clientIp } from "@/lib/client-ip";
import { requestMessages } from "@/lib/i18n/request";
import { deleteSession, saveSession } from "@/lib/session";
import type { ApiError, SessionResponse } from "@/lib/types";

/**
 * State returned by the login, sign-up and recovery forms. Values come back so the user does not
 * retype everything after an error (the password never comes back).
 */
export type FormState =
  | { error: string; field?: string; values: Record<string, string> }
  | undefined;

/** Forms that do not open a session (recover, resend): an error, or done. */
export type SubmitState = { error: string; field?: string; ok?: false } | { ok: true; error?: undefined; field?: undefined } | undefined;

export async function startSession(_previous: FormState, data: FormData): Promise<FormState> {
  const email = text(data, "email");
  const destination = safeDestination(text(data, "next"));
  const result = await openSession("auth/login", { email, password: text(data, "password") });
  if (result) return { ...result, values: { email } };
  redirect(destination);
}

export async function createAccount(_previous: FormState, data: FormData): Promise<FormState> {
  const values = {
    company_name: text(data, "company_name"),
    name: text(data, "name"),
    email: text(data, "email"),
  };
  const result = await openSession("auth/signup", { ...values, password: text(data, "password") });
  if (result) return { ...result, values };
  redirect("/dashboard");
}

export async function closeSession() {
  try {
    await backendFetch("auth/logout", { method: "POST" });
  } catch {
    // Revokes the session in the backend (best effort); the cookie is deleted anyway
  }
  await deleteSession();
  redirect("/login");
}

/**
 * Requests a password-reset link. Always shows the same message, whether or not the email has an
 * account, so it never reveals who is registered.
 */
export async function requestReset(_previous: SubmitState, data: FormData): Promise<SubmitState> {
  const error = await send("auth/password/forgot", { email: text(data, "email") });
  return error ?? { ok: true };
}

export async function resetPassword(_previous: SubmitState, data: FormData): Promise<SubmitState> {
  const error = await send("auth/password/reset", {
    token: text(data, "token"),
    password: text(data, "password"),
  });
  if (error) return error;
  // The backend closed every session, including this browser's
  await deleteSession();
  redirect("/login?reset=1");
}

/** The pricing page's contact form: no session needed. */
export async function sendContact(_previous: SubmitState, data: FormData): Promise<SubmitState> {
  const error = await send("auth/contact", { email: text(data, "email"), message: text(data, "message") });
  return error ?? { ok: true };
}

/** Sends another verification email to the session's person. */
export async function resendVerification(): Promise<SubmitState> {
  const error = await send("account/verification-email", undefined);
  return error ?? { ok: true };
}

/** Confirms the email with the link's token. Called by the /verify-email page when it opens. */
export async function verifyEmail(token: string): Promise<SubmitState> {
  const error = await send("auth/verify-email", { token });
  return error ?? { ok: true };
}

/** Returns the error to show, or undefined if the session was stored in the cookie. */
async function openSession(path: string, body: Record<string, string>) {
  let response: Response;
  try {
    response = await postInternal(path, body);
  } catch {
    return await connectionError();
  }
  if (!response.ok) return await errorOf(response);
  const session = (await response.json()) as SessionResponse;
  await saveSession(session.session_token, session.expires_at);
  return undefined;
}

/** POST without a useful response: returns the error to show, or undefined if it succeeded. */
async function send(path: string, body: Record<string, string> | undefined) {
  try {
    const response = await postInternal(path, body);
    return response.ok ? undefined : await errorOf(response);
  } catch {
    return await connectionError();
  }
}

async function postInternal(path: string, body: Record<string, string> | undefined) {
  const headers: Record<string, string> = { "x-client-ip": await clientIp() };
  if (body) headers["content-type"] = "application/json";
  return backendFetch(path, {
    method: "POST",
    headers: headers,
    body: body ? JSON.stringify(body) : undefined,
  });
}

async function errorOf(response: Response) {
  const error = ((await response.json().catch(() => null)) as ApiError | null)?.error;
  const t = await requestMessages();
  return { error: error?.message ?? t.common.serverResponded(response.status), field: error?.param };
}

async function connectionError() {
  return { error: (await requestMessages()).common.serverUnreachable };
}

function text(data: FormData, field: string) {
  const value = data.get(field);
  return typeof value === "string" ? value : "";
}

/** Internal dashboard routes only: prevents using the login to redirect to another site. */
function safeDestination(destination: string) {
  // Only dashboard paths, optionally with a query of plain characters: never another site
  return /^\/dashboard(\/[a-z0-9-]+)*(\?[A-Za-z0-9_.~%=&+-]*)?$/.test(destination) ? destination : "/dashboard";
}

/** After a password change every session is already revoked: forget the cookie and sign in again. */
export async function passwordChanged() {
  await deleteSession();
  redirect("/login?reset=1");
}
