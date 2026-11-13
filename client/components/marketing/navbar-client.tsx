"use client";

import { useEffect, useRef, useState, useSyncExternalStore, type ReactNode } from "react";
import Link from "next/link";
import {
  BookOpen,
  Bot,
  Braces,
  ChevronDown,
  CircleHelp,
  Layers,
  Menu,
  Package,
  Plug,
  Tag,
  Workflow,
  X,
  type LucideIcon,
} from "lucide-react";
import { Logo } from "@/components/brand/logo";
import { cn } from "@/lib/utils";
import { API_DOCS_URL } from "@/lib/public-api";
import { useMessages } from "@/components/i18n/i18n-provider";
import { LanguageSwitch } from "@/components/i18n/language-switch";
import { SIGNED_IN_COOKIE } from "@/lib/session-cookie";

const SIGNED_IN = new RegExp(`(?:^|; )${SIGNED_IN_COOKIE}=`);

/** Whether the browser has a session; false on the server, so the static page renders the logged-out bar. */
function useSignedIn() {
  return useSyncExternalStore(
    () => () => {},
    () => SIGNED_IN.test(document.cookie),
    () => false,
  );
}

export type NavLabels = Record<
  "product" | "howItWorks" | "pricing" | "faq" | "guide" | "developers" | "login" | "start" | "dashboard",
  string[]
>;

type MenuKey = "features" | "integrations" | "howItWorks" | "pricing" | "faq" | "docs" | "sdks" | "api" | "agents";
type Item = { key: MenuKey; href: string; icon: LucideIcon; external?: boolean };
type Group = { key: "product" | "developers"; items: Item[] };

const GROUPS: Group[] = [
  {
    key: "product",
    items: [
      { key: "integrations", href: "/#integrations", icon: Plug },
      { key: "features", href: "/#product", icon: Layers },
      { key: "howItWorks", href: "/#how-it-works", icon: Workflow },
      { key: "pricing", href: "/#pricing", icon: Tag },
      { key: "faq", href: "/#faq", icon: CircleHelp },
    ],
  },
  {
    key: "developers",
    items: [
      { key: "docs", href: "/developers", icon: BookOpen },
      { key: "sdks", href: "/developers#sdks", icon: Package },
      { key: "api", href: API_DOCS_URL, icon: Braces, external: true },
      { key: "agents", href: "/developers#agents", icon: Bot },
    ],
  },
];

/** Shows the current text but takes the width of the longest translation, so switching language moves nothing. */
function Stable({ options, current }: { options: string[]; current: string }) {
  return (
    <span className="inline-grid justify-items-center">
      {[...new Set(options)].map((option) => (
        <span
          key={option}
          aria-hidden={option !== current}
          className={cn("col-start-1 row-start-1 whitespace-nowrap", option !== current && "invisible")}
        >
          {option}
        </span>
      ))}
    </span>
  );
}

function ItemLink({ item, onPick, children, className }: { item: Item; onPick: () => void; children: ReactNode; className: string }) {
  return item.external ? (
    <a href={item.href} target="_blank" rel="noreferrer" onClick={onPick} className={className}>
      {children}
    </a>
  ) : (
    <Link href={item.href} onClick={onPick} className={className}>
      {children}
    </Link>
  );
}

/** A top link that opens its panel on hover, on click and with the keyboard; Escape or a click outside closes it. */
function Dropdown({ group, label, open, onOpen, onClose }: { group: Group; label: ReactNode; open: boolean; onOpen: () => void; onClose: () => void }) {
  const { t } = useMessages();
  const menu = t.marketing.nav.menu;
  const leave = useRef<number | undefined>(undefined);
  return (
    <div
      className="relative"
      onMouseEnter={() => {
        window.clearTimeout(leave.current);
        onOpen();
      }}
      onMouseLeave={() => {
        leave.current = window.setTimeout(onClose, 120);
      }}
    >
      <button
        type="button"
        aria-expanded={open}
        aria-haspopup="true"
        onClick={() => (open ? onClose() : onOpen())}
        className={cn(
          "flex items-center gap-1 rounded-md px-3 py-2 text-sm transition-colors hover:text-foreground",
          open ? "text-foreground" : "text-muted",
        )}
      >
        {label}
        <ChevronDown className={cn("h-3.5 w-3.5 transition-transform", open && "rotate-180")} aria-hidden />
      </button>
      <div
        className={cn(
          "absolute left-1/2 top-full z-50 w-[340px] -translate-x-1/2 pt-2 transition-all duration-150",
          open ? "visible translate-y-0 opacity-100" : "invisible -translate-y-1 opacity-0",
        )}
      >
        <div className="rounded-xl border border-border bg-surface/95 p-2 shadow-[0_24px_60px_-20px_rgb(0_0_0/0.9)] backdrop-blur">
          {group.items.map((item) => {
            const [title, text] = menu[item.key];
            const Icon = item.icon;
            return (
              <ItemLink
                key={item.key}
                item={item}
                onPick={onClose}
                className="flex items-start gap-3 rounded-lg px-3 py-2.5 transition-colors hover:bg-surface-raised"
              >
                <span className="mt-0.5 grid h-8 w-8 shrink-0 place-items-center rounded-md border border-border bg-background">
                  <Icon className="h-4 w-4 text-accent" aria-hidden />
                </span>
                <span>
                  <span className="block text-sm font-medium text-foreground">{title}</span>
                  <span className="block text-xs text-muted">{text}</span>
                </span>
              </ItemLink>
            );
          })}
        </div>
      </div>
    </div>
  );
}

export function NavbarClient({ labels }: { labels: NavLabels }) {
  const signedIn = useSignedIn();
  const [open, setOpen] = useState(false);

  // While the full-screen menu is open the page behind stays still
  useEffect(() => {
    if (!open) return;
    const previous = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    return () => {
      document.body.style.overflow = previous;
    };
  }, [open]);
  const [menu, setMenu] = useState<Group["key"] | null>(null);
  const [scrolled, setScrolled] = useState(false);
  const navRef = useRef<HTMLElement>(null);
  const { t } = useMessages();
  const n = t.marketing.nav;

  useEffect(() => {
    const onScroll = () => setScrolled(window.scrollY > 8);
    onScroll();
    window.addEventListener("scroll", onScroll, { passive: true });
    return () => window.removeEventListener("scroll", onScroll);
  }, []);

  useEffect(() => {
    if (!menu) return;
    const onKey = (event: KeyboardEvent) => event.key === "Escape" && setMenu(null);
    const onClick = (event: MouseEvent) => {
      if (!navRef.current?.contains(event.target as Node)) setMenu(null);
    };
    window.addEventListener("keydown", onKey);
    window.addEventListener("mousedown", onClick);
    return () => {
      window.removeEventListener("keydown", onKey);
      window.removeEventListener("mousedown", onClick);
    };
  }, [menu]);

  return (
    <header
      className={cn(
        "sticky top-0 z-50 border-b transition-colors duration-300",
        scrolled || open ? "border-border bg-background/95" : "border-transparent",
      )}
    >
      <div className="mx-auto flex h-16 max-w-6xl items-center justify-between px-4 sm:px-6">
        <Link href="/" aria-label={t.common.home}>
          <Logo />
        </Link>

        <nav ref={navRef} className="hidden items-center gap-1 lg:ml-auto lg:mr-4 lg:flex" aria-label={n.main}>
          {GROUPS.map((group) => (
            <Dropdown
              key={group.key}
              group={group}
              label={<Stable options={labels[group.key]} current={n[group.key]} />}
              open={menu === group.key}
              onOpen={() => setMenu(group.key)}
              onClose={() => setMenu((current) => (current === group.key ? null : current))}
            />
          ))}
          <Link href="/guide" className="rounded-md px-3 py-2 text-sm text-muted transition-colors hover:text-foreground">
            <Stable options={labels.guide} current={n.guide} />
          </Link>
        </nav>

        <div className="hidden items-center gap-2 lg:flex">
          <LanguageSwitch className="mr-1" />
          {/* Both states share one grid cell, so "Go to dashboard" takes exactly the space of the other two */}
          <div className="grid">
            <div className={cn("col-start-1 row-start-1 flex items-center gap-2", signedIn && "invisible")} aria-hidden={signedIn || undefined}>
              <Link href="/login" className="rounded-md px-3 py-2 text-sm text-muted transition-colors hover:text-foreground">
                <Stable options={labels.login} current={n.login} />
              </Link>
              <Link
                href="/signup"
                className="inline-flex h-9 items-center rounded-md bg-foreground px-4 text-sm font-medium text-background transition-all hover:bg-foreground/90 active:scale-[0.98]"
              >
                <Stable options={labels.start} current={n.start} />
              </Link>
            </div>
            <div className={cn("col-start-1 row-start-1 flex items-center", !signedIn && "invisible")} aria-hidden={!signedIn || undefined}>
              <Link
                href="/dashboard"
                className="inline-flex h-9 w-full items-center justify-center rounded-md bg-foreground px-4 text-sm font-medium text-background transition-all hover:bg-foreground/90 active:scale-[0.98]"
              >
                <Stable options={labels.dashboard} current={n.dashboard} />
              </Link>
            </div>
          </div>
        </div>

        <button
          type="button"
          className="grid h-9 w-9 place-items-center rounded-md text-muted hover:text-foreground lg:hidden"
          aria-label={open ? n.closeMenu : n.openMenu}
          aria-expanded={open}
          onClick={() => setOpen((a) => !a)}
        >
          {open ? <X className="h-5 w-5" /> : <Menu className="h-5 w-5" />}
        </button>
      </div>

      {open && (
        // Covers the whole screen under the bar; the page behind does not scroll while it is open
        <nav className="fixed inset-x-0 bottom-0 top-16 z-50 overflow-y-auto border-t border-border bg-background px-6 pb-10 pt-4 lg:hidden" aria-label={n.main}>
          {GROUPS.map((group) => (
            <div key={group.key} className="mt-2">
              <p className="px-2 pb-1 pt-4 font-mono text-[11px] uppercase tracking-[0.16em] text-subtle">{n[group.key]}</p>
              {group.items.map((item) => (
                <ItemLink
                  key={item.key}
                  item={item}
                  onPick={() => setOpen(false)}
                  className="block rounded-md px-2 py-2.5 text-lg text-muted hover:text-foreground"
                >
                  {n.menu[item.key][0]}
                </ItemLink>
              ))}
            </div>
          ))}
          <Link href="/guide" onClick={() => setOpen(false)} className="mt-4 block rounded-md px-2 py-2.5 text-lg text-muted hover:text-foreground">
            {n.guide}
          </Link>
          <LanguageSwitch className="mt-3 w-fit" />
          {signedIn ? (
            <Link
              href="/dashboard"
              onClick={() => setOpen(false)}
              className="mt-3 flex h-10 items-center justify-center rounded-md bg-foreground text-sm font-medium text-background"
            >
              {n.dashboard}
            </Link>
          ) : (
            <div className="mt-3 grid grid-cols-2 gap-2">
              <Link href="/login" className="flex h-10 items-center justify-center rounded-md border border-border text-sm">
                {n.login}
              </Link>
              <Link
                href="/signup"
                className="flex h-10 items-center justify-center rounded-md bg-foreground text-sm font-medium text-background"
              >
                {n.start}
              </Link>
            </div>
          )}
        </nav>
      )}
    </header>
  );
}
