"use server";

import { cookies } from "next/headers";
import { ENVIRONMENT_COOKIE } from "@/lib/environment";
import type { Environment } from "@/lib/types";
import { DEFAULT_LOCALE, isLocale, LOCALE_COOKIE, type Locale } from "@/lib/i18n/locales";

export async function changeEnvironment(environment: Environment) {
  (await cookies()).set(ENVIRONMENT_COOKIE, environment === "live" ? "live" : "test", {
    httpOnly: true,
    sameSite: "lax",
    path: "/",
    maxAge: 60 * 60 * 24 * 365,
  });
}

/** Saves the language chosen in the switcher; the proxy reads it on every request. */
export async function changeLanguage(locale: Locale) {
  (await cookies()).set(LOCALE_COOKIE, isLocale(locale) ? locale : DEFAULT_LOCALE, {
    sameSite: "lax",
    path: "/",
    maxAge: 60 * 60 * 24 * 365,
  });
}
