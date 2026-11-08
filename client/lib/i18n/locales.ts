/**
 * Supported languages. Spanish is the default (the product's market is Argentina); English is used
 * when the person chooses it in the language switcher, which stores the choice in a cookie.
 * Shared by the proxy, server code and client components.
 */
export const LOCALES = ["es", "en"] as const;
export type Locale = (typeof LOCALES)[number];
export const DEFAULT_LOCALE: Locale = "es";

/** Cookie with the language the person chose. */
export const LOCALE_COOKIE = "lang";

/** Request header the proxy sets with the language it used, for server actions and backend calls. */
export const LOCALE_HEADER = "x-locale";

export function isLocale(value: string | null | undefined): value is Locale {
  return LOCALES.includes(value as Locale);
}

/** The chosen language, or the default when there is no valid choice. */
export function chosenLocale(cookieValue: string | null | undefined): Locale {
  return isLocale(cookieValue) ? cookieValue : DEFAULT_LOCALE;
}
