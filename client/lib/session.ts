import "server-only";
import { cookies } from "next/headers";
import { SESSION_COOKIE, ADMIN_SESSION_COOKIE } from "./session-cookie";

/**
 * The session is an opaque token issued by the backend, stored in an httpOnly cookie: browser
 * JavaScript cannot read it, and SameSite=Lax stops other sites from using it in a POST.
 */
export async function sessionToken(): Promise<string | undefined> {
  return (await cookies()).get(SESSION_COOKIE)?.value;
}

export async function saveSession(token: string, expires: string) {
  await save(SESSION_COOKIE, token, expires);
}

export async function deleteSession() {
  (await cookies()).delete(SESSION_COOKIE);
}

/** Admin panel session. */
export async function adminSessionToken(): Promise<string | undefined> {
  return (await cookies()).get(ADMIN_SESSION_COOKIE)?.value;
}

export async function saveAdminSession(token: string, expires: string) {
  await save(ADMIN_SESSION_COOKIE, token, expires);
}

export async function deleteAdminSession() {
  (await cookies()).delete(ADMIN_SESSION_COOKIE);
}

async function save(name: string, token: string, expires: string) {
  (await cookies()).set(name, token, {
    httpOnly: true,
    secure: process.env.NODE_ENV === "production",
    sameSite: "lax",
    path: "/",
    expires: new Date(expires),
  });
}
