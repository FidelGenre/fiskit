import "server-only";
import { cookies } from "next/headers";
import type { Environment } from "./types";

export const COOKIE_AMBIENTE = "app_env";

/** Modo test por defecto, como en Stripe: no se toca producción sin elegirlo. */
export async function ambienteActual(): Promise<Environment> {
  const valor = (await cookies()).get(COOKIE_AMBIENTE)?.value;
  return valor === "live" ? "live" : "test";
}
