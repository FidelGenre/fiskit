import { Reveal } from "@/components/ui/reveal";
import type { Metadata } from "next";
import { Mail } from "lucide-react";
import { getMessages } from "@/lib/i18n/server";
import { ErrorCard } from "@/components/dashboard/error-card";
import { PageHeader } from "@/components/dashboard/page-header";
import { Card } from "@/components/ui/card";
import { TableSkeleton } from "@/components/ui/skeleton";
import { adminJson, adminErrorMessage } from "@/lib/admin";
import type { AdminContact } from "@/lib/types";
import { formatDateTime } from "@/lib/utils";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: t.admin.contacts.title };
}

export default async function AdminContactsPage() {
  const { t } = await getMessages();
  return (
    <>
      <PageHeader title={t.admin.contacts.title} description={t.admin.contacts.description} />
      <Reveal fallback={<TableSkeleton columns={3} />}>
        <Contacts />
      </Reveal>
    </>
  );
}

async function Contacts() {
  const { locale, t } = await getMessages();
  const c = t.admin.contacts;
  let contacts: AdminContact[];
  try {
    contacts = await adminJson<AdminContact[]>("contact-requests");
  } catch (e) {
    return <ErrorCard message={adminErrorMessage(e, t)} />;
  }
  if (contacts.length === 0) {
    return (
      <Card className="flex flex-col items-center gap-2 px-6 py-16 text-center">
        <Mail className="h-5 w-5 text-subtle" aria-hidden />
        <p className="text-sm font-medium">{c.empty}</p>
      </Card>
    );
  }
  return (
    <Card>
      <ul className="divide-y divide-border">
        {contacts.map((contact) => (
          <li key={contact.id} className="px-5 py-4">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <p className="text-sm font-medium">{contact.email}</p>
              <div className="flex items-center gap-3">
                <span className="text-xs tabular-nums text-subtle">{formatDateTime(contact.created_at, locale)}</span>
                <a href={`mailto:${contact.email}`} className="text-[13px] text-foreground underline-offset-4 hover:underline">
                  {c.reply}
                </a>
              </div>
            </div>
            <p className="mt-2 whitespace-pre-wrap break-words text-[13px] leading-relaxed text-muted">{contact.message}</p>
          </li>
        ))}
      </ul>
    </Card>
  );
}
