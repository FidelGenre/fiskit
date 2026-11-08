import "server-only";
import { headers } from "next/headers";

/**
 * IP de la persona, para el límite de intentos por IP del backend. Viene del primer valor de
 * X-Forwarded-For: en producción, el proxy de la plataforma (Vercel, un balanceador) debe reemplazar
 * ese header y no aceptar el que manda el navegador, o se podría falsear la IP.
 *
 * The person's IP for the backend's per-IP limit. In production the platform proxy must overwrite
 * X-Forwarded-For rather than trust the browser's value.
 */
export async function ipCliente() {
  const encabezados = await headers();
  return encabezados.get("x-forwarded-for")?.split(",")[0]?.trim() || encabezados.get("x-real-ip") || "";
}
