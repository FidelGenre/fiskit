import { Reveal } from "@/components/ui/reveal";
import type { Metadata } from "next";
import { getMessages } from "@/lib/i18n/server";
import { PageHeader } from "@/components/dashboard/page-header";
import { IssuerProfileForm } from "@/components/dashboard/issuer-profile-form";
import { NotificationsForm } from "@/components/dashboard/notifications-form";
import { ErrorCard } from "@/components/dashboard/error-card";
import { Skeleton } from "@/components/ui/skeleton";
import { currentAccount } from "@/lib/auth";
import { backendJson, errorMessage } from "@/lib/backend";
import type { Credential, IssuerProfile, NotificationSettings } from "@/lib/types";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: t.company.title };
}

/** The company's own settings: what is printed on its invoices and where it hears about them. */
export default async function CompanyPage() {
  const { t } = await getMessages();
  return (
    <>
      <PageHeader title={t.company.title} description={t.company.description} />
      <section id="invoice-details" className="scroll-mt-20" aria-labelledby="invoice-details-title">
        <h2 id="invoice-details-title" className="text-lg font-semibold tracking-tight">
          {t.issuerProfile.title}
        </h2>
        <p className="mt-1 text-[13px] text-muted">{t.issuerProfile.description}</p>
        <div className="mt-5">
          <Reveal fallback={<Skeleton className="h-[320px]" />}>
            <CompanyDetails />
          </Reveal>
        </div>
      </section>
      <section id="notifications" className="mt-12 scroll-mt-20" aria-labelledby="notifications-title">
        <h2 id="notifications-title" className="text-lg font-semibold tracking-tight">
          {t.notifications.title}
        </h2>
        <p className="mt-1 text-[13px] text-muted">{t.notifications.description}</p>
        <div className="mt-5">
          <Reveal fallback={<Skeleton className="h-[260px]" />}>
            <Notifications />
          </Reveal>
        </div>
      </section>
    </>
  );
}

async function CompanyDetails() {
  const { t } = await getMessages();
  let profile: IssuerProfile;
  let credentials: Credential[];
  try {
    [profile, credentials] = await Promise.all([
      backendJson<IssuerProfile>("documents/issuer-profile"),
      backendJson<Credential[]>("credentials"),
    ]);
  } catch (e) {
    return <ErrorCard message={errorMessage(e, t)} />;
  }
  // The company's CUIT, to fill the form from the ARCA registry; production first
  const active = credentials.filter((c) => c.status === "active");
  const cuit = (active.find((c) => c.environment === "live") ?? active[0])?.cuit ?? null;
  return <IssuerProfileForm initial={profile} cuit={cuit} />;
}

async function Notifications() {
  const { t } = await getMessages();
  let settings: NotificationSettings;
  try {
    settings = await backendJson<NotificationSettings>("documents/notifications");
  } catch (e) {
    return <ErrorCard message={errorMessage(e, t)} />;
  }
  const account = await currentAccount();
  return <NotificationsForm initial={settings} accountEmail={account?.email ?? ""} />;
}
