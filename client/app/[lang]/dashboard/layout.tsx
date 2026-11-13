import Link from "next/link";
import { Suspense } from "react";
import { FlaskConical, ShieldCheck } from "lucide-react";
import { MobileNav, Sidebar, Logo } from "@/components/dashboard/sidebar";
import { EnvironmentSwitch } from "@/components/dashboard/environment-switch";
import { EnvironmentScope } from "@/components/dashboard/environment-scope";
import { UserMenu } from "@/components/dashboard/user-menu";
import { LanguageSwitch } from "@/components/i18n/language-switch";
import { VerifyBanner } from "@/components/dashboard/verify-banner";
import { Skeleton } from "@/components/ui/skeleton";
import { currentAccount } from "@/lib/auth";
import { currentEnvironment } from "@/lib/environment";
import { initials } from "@/lib/utils";
import { getMessages } from "@/lib/i18n/server";

/**
 * Reads the environment cookie and the session's account: request data, so it goes inside Suspense.
 * If the session expired, currentAccount() redirects to login.
 */
async function TopBar() {
  const [environment, account, { t }] = await Promise.all([currentEnvironment(), currentAccount(), getMessages()]);
  return (
    <>
      {account && !account.email_verified && <VerifyBanner email={account.email} />}
      {/* Three columns: the test notice stays centred in the bar, so it never pushes the page down */}
      <header className="grid h-14 grid-cols-[1fr_auto_1fr] items-center gap-4 border-b border-border px-4 sm:px-8">
        <div className="flex min-w-0 items-center gap-3">
          <div className="md:hidden">
            <Link href="/" aria-label={t.common.home}>
              <Logo />
            </Link>
          </div>
          <p className="hidden min-w-0 truncate text-[13px] text-subtle md:block">
            {account?.company_name ?? t.dashboard.yourCompany} / {t.dashboard.panel}
          </p>
        </div>
        <EnvironmentScope fallback={<div />}>
        {environment === "test" ? (
          <div
            title={t.dashboard.testBanner}
            className="relative flex items-center justify-center gap-2 rounded-md border border-warning/25 bg-warning/[0.07] px-3 py-1.5 text-xs text-foreground xl:px-5"
          >
            <FlaskConical className="h-3.5 w-3.5 shrink-0 text-warning" aria-hidden />
            <span className="hidden whitespace-nowrap xl:inline">{t.dashboard.testBanner}</span>
            <span className="sr-only md:not-sr-only md:whitespace-nowrap xl:hidden">{t.dashboard.testBadge}</span>
          </div>
        ) : (
          <div
            title={t.dashboard.liveBanner}
            className="relative flex items-center justify-center gap-2 rounded-md border border-good/25 bg-good/[0.07] px-3 py-1.5 text-xs text-foreground xl:px-5"
          >
            <ShieldCheck className="h-3.5 w-3.5 shrink-0 text-good" aria-hidden />
            <span className="hidden whitespace-nowrap xl:inline">{t.dashboard.liveBanner}</span>
            <span className="sr-only md:not-sr-only md:whitespace-nowrap xl:hidden">{t.dashboard.liveBadge}</span>
          </div>
        )}
        </EnvironmentScope>
        <div className="flex items-center justify-end gap-3">
          <LanguageSwitch className="hidden sm:flex" />
          <EnvironmentScope>
            <div data-tour="environment">
              <EnvironmentSwitch environment={environment} />
            </div>
          </EnvironmentScope>
          {account && <UserMenu name={account.name} email={account.email} />}
        </div>
      </header>
    </>
  );
}

/** The session's company, at the bottom of the sidebar. */
async function CompanyCard() {
  const account = await currentAccount();
  if (!account) return null;
  return (
    <div className="mt-2 flex items-center gap-2.5 rounded-md border border-border bg-surface px-2.5 py-2">
      <div className="grid h-6 w-6 shrink-0 place-items-center rounded-full bg-gradient-to-br from-[#3987e5] to-[#6250d6] text-[10px] font-semibold">
        {initials(account.company_name)}
      </div>
      <div className="min-w-0">
        <p className="truncate text-[13px] font-medium">{account.company_name}</p>
        <p className="truncate text-[11px] text-subtle">{account.email}</p>
      </div>
    </div>
  );
}

export default function DashboardLayout({ children }: LayoutProps<"/[lang]/dashboard">) {
  return (
    <div className="flex min-h-screen">
      <Sidebar
        company={
          <Suspense fallback={<Skeleton className="mt-2 h-[46px]" />}>
            <CompanyCard />
          </Suspense>
        }
      />
      <div className="flex min-w-0 flex-1 flex-col">
        <Suspense fallback={<header className="h-14 border-b border-border" />}>
          <TopBar />
        </Suspense>
        <MobileNav />
        <main className="bg-grid flex-1">
          <div className="mx-auto w-full max-w-6xl px-4 py-8 sm:px-8 sm:py-10">{children}</div>
        </main>
      </div>
    </div>
  );
}
