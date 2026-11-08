import type { Metadata } from "next";
import Link from "next/link";
import { AuthShell } from "@/components/auth/auth-shell";
import { SignupForm } from "@/components/auth/signup-form";
import { getMessages } from "@/lib/i18n/server";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: t.auth.signup.metaTitle };
}

export default async function SignupPage() {
  const { t } = await getMessages();
  return (
    <AuthShell
      title={t.auth.signup.title}
      description={t.auth.signup.description}
      footer={
        <>
          {t.auth.signup.haveAccount}{" "}
          <Link href="/login" className="text-foreground underline-offset-4 hover:underline">
            {t.auth.signup.login}
          </Link>
        </>
      }
    >
      <SignupForm />
    </AuthShell>
  );
}
