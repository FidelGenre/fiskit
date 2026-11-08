import { lang } from "next/root-params";
import { DEFAULT_LOCALE, isLocale, type Locale } from "./locales";
import { MESSAGES } from "./messages";

/**
 * Language of the page being rendered, from the [lang] segment that the proxy adds to every URL.
 * For Server Components only; it keeps static pages static.
 */
export async function getLocale(): Promise<Locale> {
  const value = await lang();
  return isLocale(value) ? value : DEFAULT_LOCALE;
}

/** The texts of the page being rendered. */
export async function getMessages() {
  const locale = await getLocale();
  return { locale, t: MESSAGES[locale] };
}
