"use client";

import { API_DOCS_URL } from "@/lib/public-api";
import Link from "next/link";
import { usePublicPathname } from "@/components/i18n/use-public-pathname";
import type { ReactNode } from "react";
import {
  BookOpen,
  Blocks,
  Building2,
  CreditCard,
  FileText,
  KeyRound,
  LayoutGrid,
  PlugZap,
  ScrollText,
  Users,
} from "lucide-react";
import { cn } from "@/lib/utils";
import { Logo } from "@/components/brand/logo";
import { useMessages } from "@/components/i18n/i18n-provider";
import type { Messages } from "@/lib/i18n/messages";

export { Logo };

/** Two groups: what everyone uses to invoice, and what only those who program need. */
function groups(t: Messages) {
  return [
    {
      title: t.dashboard.billingGroup,
      items: [
        {
          href: "/dashboard",
          label: t.dashboard.nav.overview,
          icon: LayoutGrid,
        },
        {
          href: "/dashboard/invoices",
          label: t.dashboard.nav.invoices,
          icon: FileText,
        },
        {
          href: "/dashboard/customers",
          label: t.dashboard.nav.customers,
          icon: Users,
        },
        {
          href: "/dashboard/integrations",
          label: t.dashboard.nav.integrations,
          icon: Blocks,
        },
        {
          href: "/dashboard/connect",
          label: t.dashboard.nav.connect,
          icon: PlugZap,
        },
        {
          href: "/dashboard/company",
          label: t.dashboard.nav.company,
          icon: Building2,
        },
        {
          href: "/dashboard/billing",
          label: t.dashboard.nav.billing,
          icon: CreditCard,
        },
      ],
    },
    {
      title: t.dashboard.developers,
      items: [
        {
          href: "/dashboard/keys",
          label: t.dashboard.nav.keys,
          icon: KeyRound,
        },
        {
          href: "/dashboard/logs",
          label: t.dashboard.nav.logs,
          icon: ScrollText,
        },
      ],
    },
  ];
}

function navigation(t: Messages) {
  return groups(t).flatMap((group) => group.items);
}

function active(pathname: string, href: string) {
  return href === "/dashboard" ? pathname === href : pathname.startsWith(href);
}

/** @param company card with the session's company; rendered on the server */
export function Sidebar({ company }: { company: ReactNode }) {
  const pathname = usePublicPathname();
  const { t } = useMessages();
  return (
    <aside className="sticky top-0 hidden h-screen w-60 shrink-0 flex-col border-r border-border bg-background md:flex">
      <div className="flex h-14 items-center border-b border-border px-4">
        <Link href="/" aria-label={t.common.home}>
          <Logo />
        </Link>
      </div>
      <nav
        className="flex flex-1 flex-col gap-0.5 overflow-y-auto p-3"
        aria-label={t.common.sections}
      >
        {groups(t).map((group, index) => (
          <div
            key={group.title}
            className={cn("flex flex-col gap-0.5", index > 0 && "mt-5")}
          >
            <p className="px-2 pb-2 pt-1 text-[11px] font-medium uppercase tracking-wider text-subtle">
              {group.title}
            </p>
            {group.items.map(({ href, label, icon: Icon }) => {
              const isActive = active(pathname, href);
              return (
                <Link
                  key={href}
                  href={href}
                  data-tour={`nav-${href.split("/").pop()}`}
                  aria-current={isActive ? "page" : undefined}
                  className={cn(
                    "group relative flex h-9 items-center gap-2.5 rounded-md px-2.5 text-sm transition-colors",
                    isActive
                      ? "bg-surface-raised text-foreground"
                      : "text-muted hover:bg-surface hover:text-foreground",
                  )}
                >
                  {isActive && (
                    <span
                      className="absolute inset-y-2 -left-3 w-0.5 rounded-full bg-foreground"
                      aria-hidden
                    />
                  )}
                  <Icon
                    className={cn(
                      "h-4 w-4",
                      isActive
                        ? "text-foreground"
                        : "text-subtle group-hover:text-muted",
                    )}
                  />
                  {label}
                </Link>
              );
            })}
          </div>
        ))}
      </nav>
      <div className="border-t border-border p-3">
        <a
          href={API_DOCS_URL}
          target="_blank"
          rel="noreferrer"
          className="flex h-9 items-center gap-2.5 rounded-md px-2.5 text-sm text-muted transition-colors hover:bg-surface hover:text-foreground"
        >
          <BookOpen className="h-4 w-4 text-subtle" />
          {t.common.apiReference}
        </a>
        {company}
      </div>
    </aside>
  );
}

/** Horizontal navigation for narrow screens, where the sidebar does not fit. */
export function MobileNav() {
  const pathname = usePublicPathname();
  const { t } = useMessages();
  return (
    <nav
      className="flex gap-1 overflow-x-auto border-b border-border px-4 py-2 md:hidden"
      aria-label={t.common.sections}
    >
      {navigation(t).map(({ href, label, icon: Icon }) => (
        <Link
          key={href}
          href={href}
          data-tour={`nav-${href.split("/").pop()}`}
          className={cn(
            "flex h-8 shrink-0 items-center gap-1.5 rounded-md px-2.5 text-[13px]",
            active(pathname, href)
              ? "bg-surface-raised text-foreground"
              : "text-muted",
          )}
        >
          <Icon className="h-3.5 w-3.5" />
          {label}
        </Link>
      ))}
    </nav>
  );
}
