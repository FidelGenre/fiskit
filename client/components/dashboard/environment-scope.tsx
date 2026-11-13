"use client";

import type { ReactNode } from "react";
import { usePublicPathname } from "@/components/i18n/use-public-pathname";

/**
 * Pages whose content is the same in test and production: the company details, the integrations (each has
 * its own setting for where sales are invoiced), the plan and the account. The environment selector and the
 * test notice are hidden there, so nobody thinks they change something.
 */
const SHARED = ["/dashboard/company", "/dashboard/integrations", "/dashboard/billing", "/dashboard/account"];

export function EnvironmentScope({ children, fallback = null }: { children: ReactNode; fallback?: ReactNode }) {
  const pathname = usePublicPathname();
  return SHARED.some((path) => pathname.startsWith(path)) ? fallback : children;
}
