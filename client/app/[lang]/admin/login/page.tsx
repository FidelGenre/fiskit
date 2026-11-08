import { Suspense } from "react";
import type { Metadata } from "next";
import { AdminLoginForm } from "@/components/admin/admin-login-form";
import { AuthShell } from "@/components/auth/auth-shell";
import { Skeleton } from "@/components/ui/skeleton";
import { getMessages } from "@/lib/i18n/server";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: t.admin.metaTitle, robots: { index: false } };
}

export default async function AdminLoginPage({ searchParams }: PageProps<"/[lang]/admin/login">) {
  const { t } = await getMessages();
  return (
    <AuthShell title={t.admin.login.title} description={t.admin.login.description} footer={t.admin.login.footer}>
      <Suspense fallback={<Skeleton className="h-52" />}>
        <Form searchParams={searchParams} />
      </Suspense>
    </AuthShell>
  );
}

async function Form({ searchParams }: { searchParams: PageProps<"/[lang]/admin/login">["searchParams"] }) {
  const { expired } = await searchParams;
  return <AdminLoginForm sessionExpired={expired === "1"} />;
}
