"use client";

import type { ReactNode } from "react";
import { usePublicPathname } from "@/components/i18n/use-public-pathname";

/**
 * Pages whose content is the same in test and production: the company details, the plan and the account. The environment selector and the
 * environment notice are hidden there, so nobody thinks they change something.
 */
const SHARED = ["/dashboard/company", "/dashboard/billing", "/dashboard/account"];

export function EnvironmentScope({ children, fallback = null }: { children: ReactNode; fallback?: ReactNode }) {
  const pathname = usePublicPathname();
  return SHARED.some((path) => pathname.startsWith(path)) ? fallback : children;
}
