import { headers } from "next/headers";
import { isLocale, LOCALE_HEADER, negotiateLocale, type Locale } from "./locales";
import { MESSAGES } from "./messages";

/**
 * Language of the current request, for Server Actions, Route Handlers and backend calls, where the
 * [lang] segment is not available: the one the proxy chose, or else the browser's Accept-Language.
 */
export async function requestLocale(): Promise<Locale> {
  const requestHeaders = await headers();
  const chosen = requestHeaders.get(LOCALE_HEADER);
  return isLocale(chosen) ? chosen : negotiateLocale(requestHeaders.get("accept-language"));
}

export async function requestMessages() {
  return MESSAGES[await requestLocale()];
}
