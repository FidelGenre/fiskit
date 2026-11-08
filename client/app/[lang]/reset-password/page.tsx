import { Suspense } from "react";
import type { Metadata } from "next";
import Link from "next/link";
import { AuthShell } from "@/components/auth/auth-shell";
import { Notice } from "@/components/auth/notice";
import { ResetPasswordForm } from "@/components/auth/recovery-forms";
import { Skeleton } from "@/components/ui/skeleton";
import { getMessages } from "@/lib/i18n/server";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  // The token is in the URL: never send it to other sites as the referrer
  return { title: t.auth.reset.metaTitle, referrer: "no-referrer" };
}

export default async function ResetPasswordPage({ searchParams }: PageProps<"/[lang]/reset-password">) {
  const { t } = await getMessages();
  return (
    <AuthShell
      title={t.auth.reset.title}
      description={t.auth.reset.description}
      footer={
        <Link href="/login" className="text-foreground underline-offset-4 hover:underline">
          {t.auth.reset.backToLogin}
        </Link>
      }
    >
      <Suspense fallback={<Skeleton className="h-40" />}>
        <Form searchParams={searchParams} />
      </Suspense>
    </AuthShell>
  );
}

async function Form({ searchParams }: { searchParams: PageProps<"/[lang]/reset-password">["searchParams"] }) {
  const [{ token }, { t }] = await Promise.all([searchParams, getMessages()]);
  if (typeof token !== "string" || !token) {
    return (
      <Notice tone="error">
        {t.auth.reset.missingLink}{" "}
        <Link href="/forgot-password" className="underline underline-offset-4">
          {t.auth.reset.requestNew}
        </Link>
      </Notice>
    );
  }
  return <ResetPasswordForm token={token} />;
}
