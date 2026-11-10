"use client";

import { usePathname } from "next/navigation";
import { LOCALES } from "@/lib/i18n/locales";

const LOCALE_PREFIX = new RegExp(`^/(${LOCALES.join("|")})(?=/|$)`);

/**
 * The pathname the browser shows, without the language segment. The proxy rewrites /dashboard/keys to
 * /es/dashboard/keys, and the page's static shell is prerendered with that internal path while the browser
 * hydrates with the public one: comparing links against the raw pathname marked a different item as active
 * on each side, a hydration mismatch that made React re-render the whole page.
 */
export function usePublicPathname(): string {
  return usePathname().replace(LOCALE_PREFIX, "") || "/";
}
