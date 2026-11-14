"use client";

import Link from "next/link";
import { usePublicPathname } from "@/components/i18n/use-public-pathname";
import { Building2, CreditCard, Filter, Gauge, History, Mail, Radio } from "lucide-react";
import { cn } from "@/lib/utils";
import { useMessages } from "@/components/i18n/i18n-provider";

/** Admin panel tabs. */
export function AdminNav() {
  const pathname = usePublicPathname();
  const { t } = useMessages();
  const sections = [
    { href: "/admin", label: t.admin.nav.companies, icon: Building2 },
    { href: "/admin/funnel", label: t.admin.nav.funnel, icon: Filter },
    { href: "/admin/billing", label: t.admin.nav.billing, icon: CreditCard },
    { href: "/admin/system", label: t.admin.nav.system, icon: Gauge },
    { href: "/admin/live", label: t.admin.nav.live, icon: Radio },
    { href: "/admin/activity", label: t.admin.nav.activity, icon: History },
    { href: "/admin/contacts", label: t.admin.nav.contacts, icon: Mail },
  ];
  return (
    <nav className="flex gap-1 overflow-x-auto" aria-label={t.admin.nav.label}>
      {sections.map(({ href, label, icon: Icon }) => {
        const active =
          href === "/admin" ? pathname === href || pathname.startsWith("/admin/companies/") : pathname.startsWith(href);
        return (
          <Link
            key={href}
            href={href}
            aria-current={active ? "page" : undefined}
            className={cn(
              "flex h-8 shrink-0 items-center gap-1.5 rounded-md px-2.5 text-[13px] transition-colors",
              active ? "bg-surface-raised text-foreground" : "text-muted hover:text-foreground",
            )}
          >
            <Icon className="h-3.5 w-3.5" aria-hidden />
            {label}
          </Link>
        );
      })}
    </nav>
  );
}
