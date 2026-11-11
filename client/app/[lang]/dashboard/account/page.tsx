import type { Metadata } from "next";
import { redirect } from "next/navigation";
import { getMessages } from "@/lib/i18n/server";
import { PageHeader } from "@/components/dashboard/page-header";
import { PasswordForm, ProfileForm } from "@/components/dashboard/account-forms";
import { Skeleton } from "@/components/ui/skeleton";
import { Reveal } from "@/components/ui/reveal";
import { currentAccount } from "@/lib/auth";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: t.account.title };
}

export default async function AccountPage() {
  const { t } = await getMessages();
  return (
    <>
      <PageHeader title={t.account.title} description={t.account.description} />
      <Reveal fallback={<Skeleton className="h-64" />}>
        <Profile />
      </Reveal>
      <section className="mt-12" aria-labelledby="password-title">
        <h2 id="password-title" className="text-lg font-semibold tracking-tight">
          {t.account.passwordTitle}
        </h2>
        <p className="mt-1 text-[13px] text-muted">{t.account.passwordDescription}</p>
        <div className="mt-5">
          <PasswordForm />
        </div>
      </section>
    </>
  );
}

async function Profile() {
  const account = await currentAccount();
  if (!account) redirect("/login");
  return <ProfileForm account={account} />;
}
