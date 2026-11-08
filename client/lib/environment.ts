import "server-only";
import { cookies } from "next/headers";
import type { Environment } from "./types";

export const ENVIRONMENT_COOKIE = "app_env";

/** Test mode by default, like Stripe: production is never touched without choosing it. */
export async function currentEnvironment(): Promise<Environment> {
  const value = (await cookies()).get(ENVIRONMENT_COOKIE)?.value;
  return value === "live" ? "live" : "test";
}
