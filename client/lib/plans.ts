import type { Locale } from "@/lib/i18n/locales";

/** Subscription plan codes, as the API returns them. */
export type PlanCode = "free" | "starter" | "pro" | "enterprise";

export const PLAN_CODES: PlanCode[] = ["free", "starter", "pro", "enterprise"];

/**
 * Prices in Argentine pesos per month, and the live invoices included per CUIT. The backend enforces the
 * quotas (domain/billing/Plan.java); keep both in sync.
 */
export const PLANS: Record<PlanCode, { quota: number | null; price: number | null; extraInvoice: number | null }> = {
  free: { quota: 50, price: 0, extraInvoice: null },
  starter: { quota: 500, price: 13_000, extraInvoice: 30 },
  pro: { quota: 3_000, price: 30_000, extraInvoice: 15 },
  enterprise: { quota: null, price: null, extraInvoice: null },
};

/**
 * Pesos per US dollar, only to show an approximate USD price next to the real one in pesos. Updated by
 * hand (value of 2026-11-09), so the shown price does not move every day.
 */
export const PESOS_PER_USD = 1_545;

/** "≈ USD 8": the peso price converted and rounded, as a reference. */
export function approximateUsd(pesos: number) {
  return `≈ USD ${Math.max(1, Math.round(pesos / PESOS_PER_USD))}`;
}

/** Full amount with thousands separators, never abbreviated: "$14.900" or "$14,900". */
export function formatPesos(amount: number, locale: Locale) {
  return `$${formatCount(amount, locale)}`;
}

/** Whole number with thousands separators, never abbreviated. */
export function formatCount(value: number, locale: Locale) {
  return new Intl.NumberFormat(locale === "en" ? "en-US" : "es-AR", { maximumFractionDigits: 0 }).format(value);
}
