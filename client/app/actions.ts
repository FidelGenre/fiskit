"use server";

import { cookies } from "next/headers";
import { ENVIRONMENT_COOKIE } from "@/lib/environment";
import type { Environment } from "@/lib/types";

export async function changeEnvironment(environment: Environment) {
  (await cookies()).set(ENVIRONMENT_COOKIE, environment === "live" ? "live" : "test", {
    httpOnly: true,
    sameSite: "lax",
    path: "/",
    maxAge: 60 * 60 * 24 * 365,
  });
}
