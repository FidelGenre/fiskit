import { NavbarClient, type NavLabels } from "@/components/marketing/navbar-client";
import { MESSAGES } from "@/lib/i18n/messages";
import { LOCALES } from "@/lib/i18n/locales";

const KEYS = ["product", "howItWorks", "pricing", "faq", "guide", "developers", "login", "start", "dashboard"] as const;

/**
 * The marketing navbar. Each label comes with its text in every language, so it can keep the width of the
 * longest one and nothing moves when the language changes.
 */
export function Navbar() {
  const labels = Object.fromEntries(
    KEYS.map((key) => [key, LOCALES.map((locale) => MESSAGES[locale].marketing.nav[key])]),
  ) as NavLabels;
  return <NavbarClient labels={labels} />;
}
