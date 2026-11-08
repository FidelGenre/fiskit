"use server";

import { cookies } from "next/headers";
import { COOKIE_AMBIENTE } from "@/lib/environment";
import type { Environment } from "@/lib/types";

export async function cambiarAmbiente(ambiente: Environment) {
  (await cookies()).set(COOKIE_AMBIENTE, ambiente === "live" ? "live" : "test", {
    httpOnly: true,
    sameSite: "lax",
    path: "/",
    maxAge: 60 * 60 * 24 * 365,
  });
}
