import Link from "next/link";
import { Suspense } from "react";
import { LogOut } from "lucide-react";
import { closeAdminSession } from "@/app/admin-actions";
import { AdminNav } from "@/components/admin/admin-nav";
import { Logo } from "@/components/brand/logo";
import { Badge } from "@/components/ui/badge";
import { currentAdmin } from "@/lib/admin";
import type { Metadata } from "next";
import { getMessages } from "@/lib/i18n/server";

export const metadata: Metadata = { title: { template: "%s · Admin", default: "Admin" }, robots: { index: false } };

/** Who is signed in; if the session expired, currentAdmin() redirects to the admin login. */
async function SignedInAdmin() {
  const [admin, { t }] = await Promise.all([currentAdmin(), getMessages()]);
  if (!admin) return null;
  return (
    <div className="flex items-center gap-3">
      <span className="hidden truncate text-[13px] text-muted sm:block">{admin.email}</span>
      <form action={closeAdminSession}>
        <button
          type="submit"
          className="flex h-8 items-center gap-1.5 rounded-md px-2.5 text-[13px] text-muted transition-colors hover:bg-surface-raised hover:text-foreground"
        >
          <LogOut className="h-3.5 w-3.5" aria-hidden />
          {t.admin.logout}
        </button>
      </form>
    </div>
  );
}

export default async function AdminLayout({ children }: LayoutProps<"/[lang]/admin">) {
  const { t } = await getMessages();
  return (
    <div className="flex min-h-screen flex-col">
      <header className="border-b border-border">
        <div className="mx-auto flex h-14 w-full max-w-6xl items-center justify-between gap-4 px-4 sm:px-8">
          <div className="flex items-center gap-3">
            <Link href="/" aria-label={t.common.home}>
              <Logo />
            </Link>
            <Badge tone="warning">{t.admin.badge}</Badge>
          </div>
          <Suspense fallback={<div className="h-8 w-24" />}>
            <SignedInAdmin />
          </Suspense>
        </div>
        <div className="mx-auto w-full max-w-6xl px-4 pb-2 sm:px-8">
          <AdminNav />
        </div>
      </header>
      <main className="bg-grid flex-1">
        <div className="mx-auto w-full max-w-6xl px-4 py-8 sm:px-8 sm:py-10">{children}</div>
      </main>
    </div>
  );
}
