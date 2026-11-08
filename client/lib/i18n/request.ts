import { cookies, headers } from "next/headers";
import { chosenLocale, isLocale, LOCALE_COOKIE, LOCALE_HEADER, type Locale } from "./locales";
import { MESSAGES } from "./messages";

/**
 * Language of the current request, for Server Actions, Route Handlers and backend calls, where the
 * [lang] segment is not available: the one the proxy used, or else the person's choice (cookie).
 */
export async function requestLocale(): Promise<Locale> {
  const chosen = (await headers()).get(LOCALE_HEADER);
  if (isLocale(chosen)) return chosen;
  return chosenLocale((await cookies()).get(LOCALE_COOKIE)?.value);
}

export async function requestMessages() {
  return MESSAGES[await requestLocale()];
}
