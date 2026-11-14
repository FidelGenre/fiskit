import type { Metadata } from "next";
import { ExternalLink } from "lucide-react";
import { ErrorCard } from "@/components/dashboard/error-card";
import { PageHeader } from "@/components/dashboard/page-header";
import { StatTile } from "@/components/dashboard/stat-tile";
import { Card } from "@/components/ui/card";
import { Reveal } from "@/components/ui/reveal";
import { Skeleton } from "@/components/ui/skeleton";
import { adminErrorMessage, adminJson } from "@/lib/admin";
import { getMessages } from "@/lib/i18n/server";
import type { AdminSystem } from "@/lib/types";
import { cn, formatDate, formatDateTime, formatNumber } from "@/lib/utils";

const BACKUPS_URL = "https://github.com/fiskitapp/fiskit/actions/workflows/backup.yml";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: t.admin.system.title };
}

export default async function AdminSystemPage() {
  const { t } = await getMessages();
  return (
    <>
      <PageHeader title={t.admin.system.title} description={t.admin.system.description} />
      <Reveal fallback={<Skeleton className="h-[560px]" />}>
        <SystemHealth />
      </Reveal>
    </>
  );
}

async function SystemHealth() {
  const { t, locale } = await getMessages();
  const s = t.admin.system;
  let system: AdminSystem;
  try {
    system = await adminJson<AdminSystem>("system");
  } catch (e) {
    return <ErrorCard message={adminErrorMessage(e, t)} />;
  }
  // A queue that has not moved in 15 minutes means the sender is not working
  const queueStuck = olderThan(system.oldest_pending, 15 * 60_000);

  return (
    <div className="flex flex-col gap-6">
      <div className="grid grid-cols-2 gap-4 lg:grid-cols-3">
        <Tile
          label={s.emailsPending}
          value={formatNumber(system.emails_pending, locale)}
          bad={queueStuck}
          detail={system.oldest_pending ? s.oldest(formatDateTime(system.oldest_pending, locale)) : undefined}
        />
        <Tile label={s.emailsFailed} value={formatNumber(system.emails_failed, locale)} bad={system.emails_failed > 0} />
        <Tile label={s.webhooksFailed} value={formatNumber(system.webhooks_failed, locale)} bad={system.webhooks_failed > 0} />
        <Tile
          label={s.invoicesStuck}
          value={formatNumber(system.invoices_stuck, locale)}
          bad={system.invoices_stuck > 0}
          detail={s.invoicesStuckDetail}
        />
        <Tile label={s.liveRejected} value={formatNumber(system.live_rejected, locale)} bad={system.live_rejected > 0} />
        <Tile
          label={s.toDelete}
          value={formatNumber(system.unverified_to_delete, locale)}
          detail={s.toDeleteDetail(system.unverified_days)}
        />
      </div>

      <div className="grid gap-6 lg:grid-cols-2">
        <Card className="overflow-hidden">
          <h2 className="border-b border-border px-5 py-3 text-sm font-semibold">{s.failedEmails}</h2>
          {system.failed_emails.length === 0 ? (
            <p className="px-5 py-8 text-center text-[13px] text-muted">{s.noFailedEmails}</p>
          ) : (
            <ul className="divide-y divide-border text-[13px]">
              {system.failed_emails.map((email, index) => (
                <li key={index} className="px-5 py-2.5">
                  <p className="truncate">{email.subject}</p>
                  <p className="text-xs text-subtle">
                    {email.recipient} · {formatDateTime(email.created_at, locale)}
                  </p>
                  {email.error && <p className="mt-0.5 line-clamp-2 text-xs text-critical">{email.error}</p>}
                </li>
              ))}
            </ul>
          )}
        </Card>

        <Card className="overflow-hidden">
          <h2 className="border-b border-border px-5 py-3 text-sm font-semibold">{s.certificates}</h2>
          {system.certificates.length === 0 ? (
            <p className="px-5 py-8 text-center text-[13px] text-muted">{s.noCertificates}</p>
          ) : (
            <ul className="divide-y divide-border text-[13px]">
              {system.certificates.map((certificate, index) => (
                <li key={index} className="flex items-center justify-between gap-3 px-5 py-2.5">
                  <span className="truncate">
                    {certificate.company_name}
                    {certificate.environment === "test" && <span className="ml-2 text-xs text-subtle">test</span>}
                  </span>
                  <span className="whitespace-nowrap text-warning">{formatDate(certificate.valid_until, locale)}</span>
                </li>
              ))}
            </ul>
          )}
        </Card>
      </div>

      <Card className="flex flex-wrap items-center justify-between gap-3 p-5">
        <div>
          <h2 className="text-sm font-semibold">{s.backups}</h2>
          <p className="mt-0.5 max-w-xl text-[13px] text-muted">{s.backupsHelp}</p>
        </div>
        <a
          href={BACKUPS_URL}
          target="_blank"
          rel="noreferrer"
          className="inline-flex h-8 items-center gap-1.5 rounded-md border border-border px-3 text-[13px] text-muted hover:border-border-strong hover:text-foreground"
        >
          {s.backupsLink}
          <ExternalLink className="h-3.5 w-3.5" aria-hidden />
        </a>
      </Card>
    </div>
  );
}

/** True if the moment is further back than the given milliseconds. */
function olderThan(iso: string | null, milliseconds: number) {
  return iso !== null && new Date().getTime() - Date.parse(iso) > milliseconds;
}

function Tile({ label, value, detail, bad }: { label: string; value: string; detail?: string; bad?: boolean }) {
  return (
    <StatTile label={label} value={value} detail={detail} className={cn(bad && "border-critical/50 [&_p:nth-child(2)]:text-critical")} />
  );
}
