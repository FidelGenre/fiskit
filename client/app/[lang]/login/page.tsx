import { Suspense } from "react";
import type { Metadata } from "next";
import Link from "next/link";
import { AuthShell } from "@/components/auth/auth-shell";
import { LoginForm } from "@/components/auth/login-form";
import { Skeleton } from "@/components/ui/skeleton";
import { getMessages } from "@/lib/i18n/server";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: t.auth.login.metaTitle };
}

export default async function LoginPage({ searchParams }: PageProps<"/[lang]/login">) {
  const { t } = await getMessages();
  return (
    <AuthShell
      title={t.auth.login.title}
      description={t.auth.login.description}
      footer={
        <>
          {t.auth.login.noAccount}{" "}
          <Link href="/signup" className="text-foreground underline-offset-4 hover:underline">
            {t.auth.login.createFree}
          </Link>
        </>
      }
    >
      {/* URL parameters are request data: they go inside Suspense */}
      <Suspense fallback={<Skeleton className="h-52" />}>
        <Form searchParams={searchParams} />
      </Suspense>
    </AuthShell>
  );
}

async function Form({ searchParams }: { searchParams: PageProps<"/[lang]/login">["searchParams"] }) {
  const { next, expired, reset } = await searchParams;
  return (
    <LoginForm
      destination={typeof next === "string" ? next : undefined}
      sessionExpired={expired === "1"}
      passwordChanged={reset === "1"}
    />
  );
}
