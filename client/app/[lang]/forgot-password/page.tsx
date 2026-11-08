import type { Metadata } from "next";
import Link from "next/link";
import { AuthShell } from "@/components/auth/auth-shell";
import { ForgotPasswordForm } from "@/components/auth/recovery-forms";
import { getMessages } from "@/lib/i18n/server";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: t.auth.forgot.metaTitle };
}

export default async function ForgotPasswordPage() {
  const { t } = await getMessages();
  return (
    <AuthShell
      title={t.auth.forgot.title}
      description={t.auth.forgot.description}
      footer={
        <>
          {t.auth.forgot.remembered}{" "}
          <Link href="/login" className="text-foreground underline-offset-4 hover:underline">
            {t.auth.forgot.login}
          </Link>
        </>
      }
    >
      <ForgotPasswordForm />
    </AuthShell>
  );
}
