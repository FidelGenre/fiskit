import "server-only";
import { cache } from "react";
import { backendJson, mensajeError } from "./backend";
import type { Account } from "./types";

/**
 * Cuenta de la sesión actual. cache() la pide una sola vez por request aunque la usen el header y la
 * barra lateral. Si la sesión venció, redirige al login; ante otro error devuelve null.
 *
 * Current session's account, fetched once per request. Redirects to login if the session expired;
 * returns null on other errors.
 */
export const cuentaActual = cache(async (): Promise<Account | null> => {
  try {
    return await backendJson<Account>("account");
  } catch (e) {
    mensajeError(e);
    return null;
  }
});
