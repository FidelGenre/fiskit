import Link from "next/link";
import type { ReactNode } from "react";
import { Logo } from "@/components/brand/logo";
import { Card } from "@/components/ui/card";
import { LanguageSwitch } from "@/components/i18n/language-switch";
import { getMessages } from "@/lib/i18n/server";

/** Shared frame for the login and sign-up screens. */
export async function AuthShell({
  title,
  description,
  footer,
  children,
}: {
  title: string;
  description: string;
  footer: ReactNode;
  children: ReactNode;
}) {
  const { t } = await getMessages();
  return (
    <main className="bg-grid relative flex min-h-screen flex-col items-center justify-center px-4 py-12">
      <LanguageSwitch className="absolute right-4 top-4" />
      <Link href="/" aria-label={t.common.home} className="mb-8">
        <Logo />
      </Link>
      <Card className="w-full max-w-sm p-6 sm:p-8">
        <h1 className="text-lg font-semibold tracking-tight">{title}</h1>
        <p className="mt-1 text-[13px] text-muted">{description}</p>
        <div className="mt-6">{children}</div>
      </Card>
      <p className="mt-6 text-[13px] text-muted">{footer}</p>
    </main>
  );
}
