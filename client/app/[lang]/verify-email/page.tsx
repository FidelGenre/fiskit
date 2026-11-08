import { Suspense } from "react";
import type { Metadata } from "next";
import Link from "next/link";
import { CheckCircle2 } from "lucide-react";
import { verifyEmail } from "@/app/auth-actions";
import { AuthShell } from "@/components/auth/auth-shell";
import { Notice } from "@/components/auth/notice";
import { Skeleton } from "@/components/ui/skeleton";
import { getMessages } from "@/lib/i18n/server";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: t.auth.verify.metaTitle, referrer: "no-referrer" };
}

export default async function VerifyEmailPage({ searchParams }: PageProps<"/[lang]/verify-email">) {
  const { t } = await getMessages();
  return (
    <AuthShell
      title={t.auth.verify.title}
      description={t.auth.verify.description}
      footer={
        <Link href="/dashboard" className="text-foreground underline-offset-4 hover:underline">
          {t.auth.verify.toDashboard}
        </Link>
      }
    >
      <Suspense fallback={<Skeleton className="h-16" />}>
        <Result searchParams={searchParams} />
      </Suspense>
    </AuthShell>
  );
}

/** Confirms when the link is opened: no login needed, the email's token is enough. */
async function Result({ searchParams }: { searchParams: PageProps<"/[lang]/verify-email">["searchParams"] }) {
  const [{ token }, { t }] = await Promise.all([searchParams, getMessages()]);
  const status = typeof token === "string" && token ? await verifyEmail(token) : undefined;
  if (status?.ok) {
    return (
      <p role="status" className="flex items-center gap-2 text-sm">
        <CheckCircle2 className="h-4 w-4 text-good" aria-hidden />
        {t.auth.verify.done}
      </p>
    );
  }
  return (
    <Notice tone="error">
      {status?.error ?? t.auth.verify.missingLink} {t.auth.verify.resendHint}
    </Notice>
  );
}
