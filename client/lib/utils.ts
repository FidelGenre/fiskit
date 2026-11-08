import { clsx, type ClassValue } from "clsx";
import { twMerge } from "tailwind-merge";

export function cn(...inputs: ClassValue[]) {
  return twMerge(clsx(inputs));
}

/*
 * Dates with our own format and a fixed time zone. Intl.DateTimeFormat with text (abbreviated months,
 * "p. m.") can return different strings in Node and in the browser, which breaks React hydration.
 * The numeric parts are stable, so the text is built by hand.
 */
const MONTHS = ["ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic"];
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

function parts(iso: string) {
  const values = Object.fromEntries(PARTS.formatToParts(new Date(iso)).map((p) => [p.type, p.value]));
  const two = (v: string) => v.padStart(2, "0");
  return {
    day: two(values.day),
    month: MONTHS[Number(values.month) - 1],
    year: values.year,
    hour: `${two(values.hour)}:${two(values.minute)}:${two(values.second)}`,
  };
}

export function formatDate(iso: string | null | undefined) {
  if (!iso) return "—";
  const { day, month, year } = parts(iso);
  return `${day} ${month} ${year}`;
}

export function formatDateTime(iso: string | null | undefined) {
  if (!iso) return "—";
  const { day, month, hour } = parts(iso);
  return `${day} ${month}, ${hour}`;
}

/** 1.284 / 12,9 k: compact for large numbers, exact for small ones. No Intl, for the same reason as dates. */
export function formatNumber(value: number) {
  const absolute = Math.abs(value);
  if (absolute >= 1_000_000) return `${(value / 1_000_000).toFixed(1).replace(".", ",")} M`;
  if (absolute >= 10_000) return `${(value / 1_000).toFixed(1).replace(".", ",")} k`;
  return value.toString().replace(/\B(?=(\d{3})+(?!\d))/g, ".");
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

/** Up to two initials for an avatar: "Empresa Demo S.A." → "ED". */
export function initials(name: string) {
  const letters = name
    .split(/\s+/)
    .filter((word) => /^\p{L}/u.test(word))
    .slice(0, 2)
    .map((word) => word[0].toUpperCase())
    .join("");
  return letters || "?";
}
