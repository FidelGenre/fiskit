import { Suspense } from "react";
import type { Metadata } from "next";
import { getMessages } from "@/lib/i18n/server";
import { PageHeader } from "@/components/dashboard/page-header";
import { ConnectWizard } from "@/components/dashboard/connect-wizard";
import { CredentialsConfig } from "@/components/dashboard/credentials-config";
import { IssuerProfileForm } from "@/components/dashboard/issuer-profile-form";
import { NotificationsForm } from "@/components/dashboard/notifications-form";
import { ErrorCard } from "@/components/dashboard/error-card";
import { Skeleton } from "@/components/ui/skeleton";
import { currentAccount } from "@/lib/auth";
import { backendJson, errorMessage } from "@/lib/backend";
import { currentEnvironment } from "@/lib/environment";
import type { AuthoritySettings, Credential, IssuerProfile, NotificationSettings } from "@/lib/types";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: t.connect.title };
}

export default async function ConnectPage() {
  const { t } = await getMessages();
  return (
    <>
      <PageHeader
        title={t.connect.title}
        description={t.connect.description}
      />
      <Suspense fallback={<Skeleton className="h-[720px]" />}>
        <Wizard />
      </Suspense>
      <section id="invoice-details" className="mt-12 scroll-mt-20" aria-labelledby="invoice-details-title">
        <h2 id="invoice-details-title" className="text-lg font-semibold tracking-tight">
          {t.issuerProfile.title}
        </h2>
        <p className="mt-1 text-[13px] text-muted">{t.issuerProfile.description}</p>
        <div className="mt-5">
          <Suspense fallback={<Skeleton className="h-[320px]" />}>
            <InvoiceDetails />
          </Suspense>
        </div>
      </section>
      <section id="notifications" className="mt-12 scroll-mt-20" aria-labelledby="notifications-title">
        <h2 id="notifications-title" className="text-lg font-semibold tracking-tight">
          {t.notifications.title}
        </h2>
        <p className="mt-1 text-[13px] text-muted">{t.notifications.description}</p>
        <div className="mt-5">
          <Suspense fallback={<Skeleton className="h-[260px]" />}>
            <Notifications />
          </Suspense>
        </div>
      </section>
      {/* The certificates live here: they are part of connecting with ARCA */}
      <section id="certificates" className="mt-12 scroll-mt-20" aria-labelledby="certificates-title">
        <h2 id="certificates-title" className="text-lg font-semibold tracking-tight">
          {t.credentials.title}
        </h2>
        <p className="mt-1 text-[13px] text-muted">{t.credentials.description}</p>
        <div className="mt-5">
          <Suspense fallback={<Skeleton className="h-[420px]" />}>
            <Certificates />
          </Suspense>
        </div>
      </section>
    </>
  );
}

async function InvoiceDetails() {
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

async function Certificates() {
  const { t } = await getMessages();
  let credentials: Credential[];
  try {
    credentials = await backendJson<Credential[]>("credentials");
  } catch (e) {
    return <ErrorCard message={errorMessage(e, t)} />;
  }
  return <CredentialsConfig initial={credentials} />;
}

async function Wizard() {
  const [environment, { t }] = await Promise.all([currentEnvironment(), getMessages()]);
  let settings: AuthoritySettings;
  let credentials: Credential[];
  try {
    [settings, credentials] = await Promise.all([
      backendJson<AuthoritySettings>("authority/settings"),
      backendJson<Credential[]>("credentials"),
    ]);
  } catch (e) {
    return <ErrorCard message={errorMessage(e, t)} />;
  }
  const account = await currentAccount();
  const activeCredential = credentials.find((c) => c.environment === environment && c.status === "active") ?? null;
  return (
    <ConnectWizard
      // Changing the environment restarts the wizard from scratch
      key={environment}
      environment={environment}
      companyName={account?.company_name ?? ""}
      settings={settings}
      activeCredential={activeCredential}
    />
  );
}
