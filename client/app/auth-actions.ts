"use server";

import { redirect } from "next/navigation";
import { backendFetch } from "@/lib/backend";
import { ipCliente } from "@/lib/client-ip";
import { borrarSesion, guardarSesion } from "@/lib/session";
import type { ApiError, SessionResponse } from "@/lib/types";

/**
 * Estado que devuelven los formularios de login, alta y recuperación. Los valores se devuelven para
 * no hacer retipear todo ante un error (la contraseña nunca se devuelve).
 *
 * State returned by the auth forms. Values come back so the user does not retype them (the password
 * never does).
 */
export type EstadoFormulario =
  | { error: string; campo?: string; valores: Record<string, string> }
  | undefined;

/** Formularios que no abren sesión (recuperar, reenviar): error, o listo. */
export type EstadoEnvio = { error: string; campo?: string; ok?: false } | { ok: true; error?: undefined; campo?: undefined } | undefined;

export async function iniciarSesion(_previo: EstadoFormulario, datos: FormData): Promise<EstadoFormulario> {
  const email = texto(datos, "email");
  const destino = destinoSeguro(texto(datos, "next"));
  const resultado = await abrirSesion("auth/login", { email, password: texto(datos, "password") });
  if (resultado) return { ...resultado, valores: { email } };
  redirect(destino);
}

export async function crearCuenta(_previo: EstadoFormulario, datos: FormData): Promise<EstadoFormulario> {
  const valores = {
    company_name: texto(datos, "company_name"),
    name: texto(datos, "name"),
    email: texto(datos, "email"),
  };
  const resultado = await abrirSesion("auth/signup", { ...valores, password: texto(datos, "password") });
  if (resultado) return { ...resultado, valores };
  redirect("/dashboard");
}

export async function cerrarSesion() {
  try {
    // Revoca la sesión en el backend; si no responde, igual se borra la cookie
    await backendFetch("auth/logout", { method: "POST" });
  } catch {
    // Revoking is best effort; the cookie is deleted anyway
  }
  await borrarSesion();
  redirect("/login");
}

/**
 * Pide el enlace para elegir otra contraseña. Siempre muestra el mismo mensaje, tenga o no cuenta
 * el email, para no revelar quién está registrado.
 *
 * Requests a password-reset link. Always shows the same message so it never reveals who has an account.
 */
export async function pedirRestablecimiento(_previo: EstadoEnvio, datos: FormData): Promise<EstadoEnvio> {
  const error = await enviar("auth/password/forgot", { email: texto(datos, "email") });
  return error ?? { ok: true };
}

export async function restablecerContrasenia(_previo: EstadoEnvio, datos: FormData): Promise<EstadoEnvio> {
  const error = await enviar("auth/password/reset", {
    token: texto(datos, "token"),
    password: texto(datos, "password"),
  });
  if (error) return error;
  // El backend cerró todas las sesiones: también la de este navegador, si había una
  // The backend closed every session, including this browser's
  await borrarSesion();
  redirect("/login?reset=1");
}

/** Manda otro email de verificación a la persona de la sesión. */
export async function reenviarVerificacion(): Promise<EstadoEnvio> {
  const error = await enviar("account/verification-email", undefined);
  return error ?? { ok: true };
}

/**
 * Confirma el email con el token del enlace. Lo llama la página /verify-email al abrirse.
 * Confirms the email with the link's token; called by the /verify-email page.
 */
export async function verificarEmail(token: string): Promise<EstadoEnvio> {
  const error = await enviar("auth/verify-email", { token });
  return error ?? { ok: true };
}

/** Devuelve el error para mostrar, o undefined si la sesión quedó guardada en la cookie. */
async function abrirSesion(ruta: string, cuerpo: Record<string, string>) {
  let respuesta: Response;
  try {
    respuesta = await postInterno(ruta, cuerpo);
  } catch {
    return sinConexion();
  }
  if (!respuesta.ok) return await errorDe(respuesta);
  const sesion = (await respuesta.json()) as SessionResponse;
  await guardarSesion(sesion.session_token, sesion.expires_at);
  return undefined;
}

/** POST sin respuesta útil: devuelve el error para mostrar, o undefined si salió bien. */
async function enviar(ruta: string, cuerpo: Record<string, string> | undefined) {
  try {
    const respuesta = await postInterno(ruta, cuerpo);
    return respuesta.ok ? undefined : await errorDe(respuesta);
  } catch {
    return sinConexion();
  }
}

async function postInterno(ruta: string, cuerpo: Record<string, string> | undefined) {
  const encabezados: Record<string, string> = { "x-client-ip": await ipCliente() };
  if (cuerpo) encabezados["content-type"] = "application/json";
  return backendFetch(ruta, {
    method: "POST",
    headers: encabezados,
    body: cuerpo ? JSON.stringify(cuerpo) : undefined,
  });
}

async function errorDe(respuesta: Response) {
  const error = ((await respuesta.json().catch(() => null)) as ApiError | null)?.error;
  return { error: error?.message ?? `El servidor respondió ${respuesta.status}`, campo: error?.param };
}

function sinConexion() {
  return { error: "No se pudo conectar con el servidor. Probá de nuevo en unos minutos." };
}

function texto(datos: FormData, campo: string) {
  const valor = datos.get(campo);
  return typeof valor === "string" ? valor : "";
}

/** Solo rutas internas del dashboard: evita usar el login para redirigir a otro sitio. */
function destinoSeguro(destino: string) {
  return /^\/dashboard(\/[a-z0-9-]+)*$/.test(destino) ? destino : "/dashboard";
}
