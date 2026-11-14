import { clsx, type ClassValue } from "clsx";
import { twMerge } from "tailwind-merge";
import type { Locale } from "@/lib/i18n/locales";

export function cn(...inputs: ClassValue[]) {
  return twMerge(clsx(inputs));
}

/*
 * Dates with our own format and a fixed time zone. Intl.DateTimeFormat with text (abbreviated months,
 * "p. m.") can return different strings in Node and in the browser, which breaks React hydration.
 * The numeric parts are stable, so the text is built by hand.
 */
const MONTHS: Record<Locale, string[]> = {
  en: ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"],
  es: ["ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic"],
};
const PARTS = new Intl.DateTimeFormat("en-US", {
  timeZone: "America/Argentina/Buenos_Aires",
  year: "numeric",
  month: "numeric",
  day: "numeric",
  hour: "numeric",
  minute: "numeric",
  second: "numeric",
  hourCycle: "h23",
});

function parts(iso: string, locale: Locale) {
  const values = Object.fromEntries(PARTS.formatToParts(new Date(iso)).map((p) => [p.type, p.value]));
  const two = (v: string) => v.padStart(2, "0");
  return {
    day: two(values.day),
    month: MONTHS[locale][Number(values.month) - 1],
    year: values.year,
    hour: `${two(values.hour)}:${two(values.minute)}:${two(values.second)}`,
  };
}

/** Nov 8, 2026 in English; 08 nov 2026 in Spanish. */
export function formatDate(iso: string | null | undefined, locale: Locale) {
  if (!iso) return "—";
  const { day, month, year } = parts(iso, locale);
  return locale === "en" ? `${month} ${Number(day)}, ${year}` : `${day} ${month} ${year}`;
}

/** A calendar day (2026-11-14) as formatDate shows it, without moving it a day in Argentina's time zone. */
export function formatDay(day: string | null | undefined, locale: Locale) {
  return day ? formatDate(`${day.slice(0, 10)}T12:00:00Z`, locale) : "—";
}

export function formatDateTime(iso: string | null | undefined, locale: Locale) {
  if (!iso) return "—";
  const { day, month, hour } = parts(iso, locale);
  return locale === "en" ? `${month} ${Number(day)}, ${hour}` : `${day} ${month}, ${hour}`;
}

/**
 * Compact for large numbers, exact for small ones: 1,284 / 12.9k in English, 1.284 / 12,9 k in Spanish.
 * No Intl, for the same reason as dates.
 */
export function formatNumber(value: number, locale: Locale) {
  const [thousands, decimal, gap] = locale === "en" ? [",", ".", ""] : [".", ",", " "];
  const absolute = Math.abs(value);
  if (absolute >= 1_000_000) return `${(value / 1_000_000).toFixed(1).replace(".", decimal)}${gap}M`;
  if (absolute >= 10_000) return `${(value / 1_000).toFixed(1).replace(".", decimal)}${gap}k`;
  return value.toString().replace(/\B(?=(\d{3})+(?!\d))/g, thousands);
}

/** One decimal with the language's decimal separator: 97.5 / 97,5. */
export function formatDecimal(value: number, locale: Locale) {
  const text = value.toFixed(1);
  return locale === "en" ? text : text.replace(".", ",");
}

/**
 * Money with two decimals and the language's separators: $ 1.234,50 / $ 1,234.50. No Intl, so the server and
 * the browser always print the same.
 */
export function formatMoney(amount: number | string, locale: Locale, currency = "PES") {
  const value = Number(amount);
  const [whole, cents] = Math.abs(value).toFixed(2).split(".");
  const [thousands, decimal] = locale === "en" ? [",", "."] : [".", ","];
  const text = `${value < 0 ? "-" : ""}${whole.replace(/\B(?=(\d{3})+(?!\d))/g, thousands)}${decimal}${cents}`;
  return currency === "PES" ? `$ ${text}` : `${currency} ${text}`;
}

export function formatCuit(cuit: string) {
  return cuit.length === 11 ? `${cuit.slice(0, 2)}-${cuit.slice(2, 10)}-${cuit.slice(10)}` : cuit;
}

/** Same rule as the backend: modulo 11 with weights 5,4,3,2,7,6,5,4,3,2. */
export function isValidCuit(cuit: string) {
  const digits = cuit.replace(/\D/g, "");
  if (digits.length !== 11) return false;
  const weights = [5, 4, 3, 2, 7, 6, 5, 4, 3, 2];
  const sum = weights.reduce((total, weight, i) => total + weight * Number(digits[i]), 0);
  let check = 11 - (sum % 11);
  if (check === 11) check = 0;
  return check !== 10 && check === Number(digits[10]);
}

/** Up to two initials for an avatar: "Demo Company Inc." → "DC". */
export function initials(name: string) {
  const letters = name
    .split(/\s+/)
    .filter((word) => /^\p{L}/u.test(word))
    .slice(0, 2)
    .map((word) => word[0].toUpperCase())
    .join("");
  return letters || "?";
}
