import { Reveal } from "@/components/ui/reveal";
import type { Metadata } from "next";
import { getMessages } from "@/lib/i18n/server";
import { History } from "lucide-react";
import { ErrorCard } from "@/components/dashboard/error-card";
import { PageHeader } from "@/components/dashboard/page-header";
import { Badge } from "@/components/ui/badge";
import { Card } from "@/components/ui/card";
import { TableSkeleton } from "@/components/ui/skeleton";
import { adminJson, adminErrorMessage } from "@/lib/admin";
import type { AdminActivity } from "@/lib/types";
import { formatDateTime } from "@/lib/utils";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: t.admin.activity.title };
}

const TONES: Record<string, "neutral" | "critical" | "good" | "warning"> = {
  login: "neutral",
  suspend_company: "critical",
  reactivate_company: "good",
  change_plan: "neutral",
  grant_plan: "good",
  delete_company: "critical",
  close_company: "critical",
};

export default async function AdminActivityPage() {
  const { t } = await getMessages();
  return (
    <>
      <PageHeader title={t.admin.activity.title} description={t.admin.activity.description} />
      <Reveal fallback={<TableSkeleton columns={5} />}>
        <Actions />
      </Reveal>
    </>
  );
}

async function Actions() {
  const { locale, t } = await getMessages();
  const a = t.admin.activity;
  let actions: AdminActivity[];
  try {
    actions = await adminJson<AdminActivity[]>("activity");
  } catch (e) {
    return <ErrorCard message={adminErrorMessage(e, t)} />;
  }
  if (actions.length === 0) {
    return (
      <Card className="flex flex-col items-center gap-2 px-6 py-16 text-center">
        <History className="h-5 w-5 text-subtle" aria-hidden />
        <p className="text-sm font-medium">{a.empty}</p>
      </Card>
    );
  }
  return (
    <Card className="overflow-hidden">
      <div className="table-scroll">
        <table className="w-full min-w-[680px] text-left text-[13px]">
          <thead className="border-b border-border text-xs text-subtle">
            <tr>
              <th className="px-5 py-3 font-medium">{a.columns.date}</th>
              <th className="px-5 py-3 font-medium">{a.columns.admin}</th>
              <th className="px-5 py-3 font-medium">{a.columns.action}</th>
              <th className="px-5 py-3 font-medium">{a.columns.company}</th>
              <th className="px-5 py-3 font-medium">{a.columns.reason}</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-border">
            {actions.map((action) => {
              const tone = TONES[action.action] ?? "neutral";
              const label = a.actions[action.action] ?? action.action;
              return (
                <tr key={action.id} className="transition-colors hover:bg-surface-raised/60">
                  <td className="whitespace-nowrap px-5 py-3 tabular-nums text-muted">
                    {formatDateTime(action.created_at, locale)}
                  </td>
                  <td className="px-5 py-3 text-muted">{action.admin_email}</td>
                  <td className="px-5 py-3">
                    <Badge tone={tone}>{label}</Badge>
                  </td>
                  <td className="px-5 py-3">{action.company_name ?? "—"}</td>
                  <td className="max-w-[320px] px-5 py-3 text-muted">{action.details ?? "—"}</td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
    </Card>
  );
}
