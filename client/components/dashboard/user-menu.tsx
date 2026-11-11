"use client";

import { useEffect, useRef, useState } from "react";
import Link from "next/link";
import { LogOut, UserRound } from "lucide-react";
import { closeSession } from "@/app/auth-actions";
import { initials } from "@/lib/utils";
import { useMessages } from "@/components/i18n/i18n-provider";

/** User menu: who is signed in, and log out. */
export function UserMenu({ name, email }: { name: string; email: string }) {
  const [open, setOpen] = useState(false);
  const container = useRef<HTMLDivElement>(null);
  const { t } = useMessages();

  useEffect(() => {
    if (!open) return;
    const closeOnOutsideClick = (event: MouseEvent) => {
      if (!container.current?.contains(event.target as Node)) setOpen(false);
    };
    const closeOnEscape = (event: KeyboardEvent) => {
      if (event.key === "Escape") setOpen(false);
    };
    document.addEventListener("mousedown", closeOnOutsideClick);
    document.addEventListener("keydown", closeOnEscape);
    return () => {
      document.removeEventListener("mousedown", closeOnOutsideClick);
      document.removeEventListener("keydown", closeOnEscape);
    };
  }, [open]);

  return (
    <div ref={container} className="relative">
      <button
        type="button"
        onClick={() => setOpen((value) => !value)}
        aria-expanded={open}
        aria-haspopup="menu"
        aria-label={t.dashboard.accountOf(name)}
        className="grid h-8 w-8 place-items-center rounded-full bg-gradient-to-br from-[#3987e5] to-[#6250d6] text-[11px] font-semibold text-white transition-shadow hover:ring-2 hover:ring-border-strong focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent/60"
      >
        {initials(name)}
      </button>
      {open && (
        <div
          role="menu"
          className="absolute right-0 top-10 z-20 w-60 rounded-lg border border-border bg-surface p-1 shadow-[0_8px_30px_rgb(0_0_0/0.4)]"
        >
          <div className="px-3 py-2">
            <p className="truncate text-sm font-medium">{name}</p>
            <p className="truncate text-[12px] text-subtle">{email}</p>
          </div>
          <div className="my-1 h-px bg-border" />
          <Link
            href="/dashboard/account"
            role="menuitem"
            onClick={() => setOpen(false)}
            className="flex h-9 w-full items-center gap-2 rounded-md px-3 text-sm text-muted transition-colors hover:bg-surface-raised hover:text-foreground"
          >
            <UserRound className="h-4 w-4" aria-hidden />
            {t.account.title}
          </Link>
          <form action={closeSession}>
            <button
              type="submit"
              role="menuitem"
              className="flex h-9 w-full items-center gap-2 rounded-md px-3 text-sm text-muted transition-colors hover:bg-surface-raised hover:text-foreground"
            >
              <LogOut className="h-4 w-4" aria-hidden />
              {t.dashboard.logout}
            </button>
          </form>
        </div>
      )}
    </div>
  );
}
