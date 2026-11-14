import type { Metadata } from "next";
import Link from "next/link";
import { ErrorCard } from "@/components/dashboard/error-card";
import { PageHeader } from "@/components/dashboard/page-header";
import { Card } from "@/components/ui/card";
import { Reveal } from "@/components/ui/reveal";
import { Skeleton } from "@/components/ui/skeleton";
import { adminErrorMessage, adminJson } from "@/lib/admin";
import { getMessages } from "@/lib/i18n/server";
import type { AdminFunnel } from "@/lib/types";
import { cn, formatDay, formatNumber } from "@/lib/utils";

export async function generateMetadata(): Promise<Metadata> {
  const { t } = await getMessages();
  return { title: t.admin.funnel.title };
}

const PERIODS = [7, 30, 90] as const;
const STEPS = ["signed_up", "verified", "connected", "test_invoice", "live_invoice", "paying"] as const;

export default async function AdminFunnelPage({ searchParams }: PageProps<"/[lang]/admin/funnel">) {
  const { t } = await getMessages();
  return (
    <>
      <PageHeader title={t.admin.funnel.title} description={t.admin.funnel.description} />
      <Reveal fallback={<Skeleton className="h-[560px]" />}>
        <Funnel searchParams={searchParams} />
      </Reveal>
    </>
  );
}

async function Funnel({ searchParams }: { searchParams: PageProps<"/[lang]/admin/funnel">["searchParams"] }) {
  const [{ days: raw }, { t, locale }] = await Promise.all([searchParams, getMessages()]);
  const f = t.admin.funnel;
  const days = PERIODS.find((p) => String(p) === raw) ?? 30;
  let funnel: AdminFunnel;
  try {
    funnel = await adminJson<AdminFunnel>(`funnel?days=${days}`);
  } catch (e) {
    return <ErrorCard message={adminErrorMessage(e, t)} />;
  }
  const top = Math.max(funnel.signed_up, 1);
  const peak = Math.max(...funnel.daily.map((d) => d.companies), 1);

  return (
    <div className="flex flex-col gap-6">
      <nav className="flex gap-1" aria-label={f.title}>
        {PERIODS.map((period) => (
          <Link
            key={period}
            href={`/admin/funnel?days=${period}`}
            aria-current={period === days ? "page" : undefined}
            className={cn(
              "flex h-8 items-center rounded-md px-3 text-[13px] transition-colors",
              period === days ? "bg-surface-raised text-foreground" : "text-muted hover:text-foreground",
            )}
          >
            {f.periods[period]}
          </Link>
        ))}
      </nav>

      <Card className="p-5">
        {funnel.signed_up === 0 ? (
          <p className="py-8 text-center text-sm text-muted">{f.empty}</p>
        ) : (
          <ol className="flex flex-col gap-4">
            {STEPS.map((step, index) => {
              const value = funnel[step];
              const previous = index === 0 ? null : funnel[STEPS[index - 1]];
              const share = previous ? Math.round((value / Math.max(previous, 1)) * 100) : null;
              return (
                <li key={step} className="grid gap-1.5 sm:grid-cols-[12rem_minmax(0,1fr)_9.5rem] sm:items-center sm:gap-4">
                  <span className="text-[13px] text-muted">{f.steps[step]}</span>
                  <div className="h-6 rounded bg-surface-raised" aria-hidden>
                    <div
                      className="h-full rounded bg-accent transition-[width]"
                      style={{ width: `${Math.max((value / top) * 100, value > 0 ? 1.5 : 0)}%` }}
                    />
                  </div>
                  <span className="text-[13px] tabular-nums sm:text-right">
                    <span className="font-semibold text-foreground">{formatNumber(value, locale)}</span>
                    {share !== null && previous !== 0 && <span className="ml-1.5 text-xs text-subtle">{f.ofPrevious(`${share}%`)}</span>}
                  </span>
                </li>
              );
            })}
          </ol>
        )}
      </Card>

      <Card className="p-5">
        <div className="mb-4 flex flex-wrap items-baseline justify-between gap-2">
          <h2 className="text-sm font-semibold">{f.daily}</h2>
          <span className="text-xs text-subtle">{f.dailyTotal(formatNumber(funnel.signed_up, locale))}</span>
        </div>
        <div className="flex h-40 items-end gap-[2px]" role="img" aria-label={f.daily}>
          {funnel.daily.map((day) => (
            <div key={day.day} className="group relative flex h-full min-w-0 flex-1 items-end">
              <div
                className="w-full rounded-t-[4px] bg-accent/80 group-hover:bg-accent"
                style={{ height: `${(day.companies / peak) * 100}%`, minHeight: day.companies > 0 ? 3 : 0 }}
              />
              <span className="pointer-events-none absolute bottom-full left-1/2 z-10 mb-1 hidden -translate-x-1/2 whitespace-nowrap rounded-md border border-border bg-surface px-2 py-1 text-xs shadow-lg group-hover:block">
                {formatDay(day.day, locale)} · <span className="font-semibold">{day.companies}</span>
              </span>
            </div>
          ))}
        </div>
        <div className="mt-2 flex justify-between text-xs text-subtle">
          <span>{formatDay(funnel.daily[0]?.day, locale)}</span>
          <span>{formatDay(funnel.daily.at(-1)?.day, locale)}</span>
        </div>
        <details className="mt-4 text-[13px]">
          <summary className="cursor-pointer text-xs text-muted hover:text-foreground">{f.day} · {f.companies}</summary>
          <table className="mt-2 w-full max-w-xs text-left">
            <thead className="text-xs text-subtle">
              <tr>
                <th className="py-1 font-medium">{f.day}</th>
                <th className="py-1 text-right font-medium">{f.companies}</th>
              </tr>
            </thead>
            <tbody>
              {funnel.daily.filter((d) => d.companies > 0).map((day) => (
                <tr key={day.day}>
                  <td className="py-0.5 text-muted">{formatDay(day.day, locale)}</td>
                  <td className="py-0.5 text-right tabular-nums">{day.companies}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </details>
      </Card>
    </div>
  );
}
