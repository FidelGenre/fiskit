import "server-only";
import { cookies } from "next/headers";
import { COOKIE_SESION, COOKIE_SESION_ADMIN } from "./session-cookie";

/**
 * La sesión es un token opaco que emite el backend. Vive en una cookie httpOnly: el JavaScript del
 * navegador no puede leerla, y SameSite=Lax evita que otro sitio la use en un POST.
 *
 * The session is an opaque token issued by the backend, stored in an httpOnly cookie: browser
 * JavaScript cannot read it, and SameSite=Lax stops other sites from using it in a POST.
 */
export async function tokenSesion(): Promise<string | undefined> {
  return (await cookies()).get(COOKIE_SESION)?.value;
}

export async function guardarSesion(token: string, expira: string) {
  await guardar(COOKIE_SESION, token, expira);
}

export async function borrarSesion() {
  (await cookies()).delete(COOKIE_SESION);
}

/** Sesión del panel de admin. / Admin panel session. */
export async function tokenSesionAdmin(): Promise<string | undefined> {
  return (await cookies()).get(COOKIE_SESION_ADMIN)?.value;
}

export async function guardarSesionAdmin(token: string, expira: string) {
  await guardar(COOKIE_SESION_ADMIN, token, expira);
}

export async function borrarSesionAdmin() {
  (await cookies()).delete(COOKIE_SESION_ADMIN);
}

async function guardar(nombre: string, token: string, expira: string) {
  (await cookies()).set(nombre, token, {
    httpOnly: true,
    secure: process.env.NODE_ENV === "production",
    sameSite: "lax",
    path: "/",
    expires: new Date(expira),
  });
}
