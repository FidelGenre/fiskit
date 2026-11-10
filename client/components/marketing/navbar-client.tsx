"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { Menu, X } from "lucide-react";
import { Logo } from "@/components/brand/logo";
import { cn } from "@/lib/utils";
import { useMessages } from "@/components/i18n/i18n-provider";
import { LanguageSwitch } from "@/components/i18n/language-switch";

export type NavLabels = Record<
  "product" | "howItWorks" | "pricing" | "faq" | "guide" | "developers" | "login" | "start",
  string[]
>;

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

export function NavbarClient({ labels }: { labels: NavLabels }) {
  const [open, setOpen] = useState(false);
  const [scrolled, setScrolled] = useState(false);
  const { t } = useMessages();
  const n = t.marketing.nav;
  const links = [
    { href: "/#product", key: "product" },
    { href: "/#how-it-works", key: "howItWorks" },
    { href: "/#pricing", key: "pricing" },
    { href: "/#faq", key: "faq" },
    { href: "/guide", key: "guide" },
    { href: "/developers", key: "developers" },
  ] as const;

  useEffect(() => {
    const onScroll = () => setScrolled(window.scrollY > 8);
    onScroll();
    window.addEventListener("scroll", onScroll, { passive: true });
    return () => window.removeEventListener("scroll", onScroll);
  }, []);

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

        <nav className="hidden items-center gap-1 lg:flex" aria-label={n.main}>
          {links.map((link) => (
            <a
              key={link.href}
              href={link.href}
              className="rounded-md px-3 py-2 text-sm text-muted transition-colors hover:text-foreground"
            >
              <Stable options={labels[link.key]} current={n[link.key]} />
            </a>
          ))}
        </nav>

        <div className="hidden items-center gap-2 lg:flex">
          <LanguageSwitch className="mr-1" />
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
        <nav className="border-t border-border px-4 pb-4 pt-2 lg:hidden" aria-label={n.main}>
          {links.map((link) => (
            <a
              key={link.href}
              href={link.href}
              onClick={() => setOpen(false)}
              className="block rounded-md px-2 py-2.5 text-sm text-muted hover:text-foreground"
            >
              {n[link.key]}
            </a>
          ))}
          <LanguageSwitch className="mt-3 w-fit" />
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
        </nav>
      )}
    </header>
  );
}
