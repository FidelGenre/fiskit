import Link from "next/link";
import { AlertTriangle, FlaskConical, OctagonAlert } from "lucide-react";
import { Card } from "@/components/ui/card";
import { cn } from "@/lib/utils";
import { getMessages } from "@/lib/i18n/server";
import { formatCount, type PlanCode } from "@/lib/plans";
import type { Environment } from "@/lib/types";

/**
 * Monthly quota of real invoices. The track is a dark step of the same blue ramp as the fill; near the
 * limit the fill switches to warning and then critical, always with an icon and text. Test invoices are
 * never counted, so the test environment shows that instead of a meter.
 */
export async function QuotaMeter({
  used,
  quota,
  plan,
  environment,
}: {
  used: number;
  quota: number;
  plan: PlanCode;
  environment: Environment;
}) {
  const { locale, t } = await getMessages();
  const q = t.dashboard.quota;
  const planName = t.marketing.pricing.plans[plan].name;
  const plansLink = (
    <Link href="/dashboard/billing" className="mt-auto pt-3 text-xs text-muted underline-offset-4 hover:text-foreground hover:underline">
      {q.seePlans}
    </Link>
  );

  if (environment === "test") {
    return (
      <Card className="flex flex-col p-5">
        <p className="text-[13px] text-muted">{q.title(planName)}</p>
        <p className="mt-3 flex items-center gap-2 text-sm text-foreground">
          <FlaskConical className="h-4 w-4 text-accent" aria-hidden />
          {q.testUnlimited}
        </p>
        <p className="mt-2 text-xs text-muted">{q.liveIncluded(formatCount(quota, locale))}</p>
        {plansLink}
      </Card>
    );
  }

  const ratio = quota > 0 ? used / quota : 0;
  const percentage = Math.round(ratio * 100);
  const status = ratio >= 1 ? "critical" : ratio >= 0.8 ? "warning" : "normal";

  return (
    <Card className="flex flex-col p-5">
      <p className="text-[13px] text-muted">{q.title(planName)}</p>
      <p className="mt-3 text-3xl font-semibold tracking-tight">
        {percentage}
        <span className="text-xl text-muted">%</span>
      </p>
      <div
        role="meter"
        aria-label={q.meter}
        aria-valuemin={0}
        aria-valuemax={quota}
        aria-valuenow={used}
        className="mt-4 h-2 w-full overflow-hidden rounded-full bg-accent-track"
      >
        <div
          className={cn(
            "h-full rounded-full transition-[width] duration-500",
            status === "critical" ? "bg-critical" : status === "warning" ? "bg-warning" : "bg-accent",
          )}
          style={{ width: `${Math.min(100, Math.max(percentage, used > 0 ? 2 : 0))}%` }}
        />
      </div>
      <p className="mt-2 text-xs text-muted">{q.usage(formatCount(used, locale), formatCount(quota, locale))}</p>
      {status !== "normal" && (
        <p className="mt-2 flex items-start gap-1.5 text-xs text-foreground">
          {status === "critical" ? (
            <OctagonAlert className="mt-px h-3.5 w-3.5 shrink-0 text-critical" aria-hidden />
          ) : (
            <AlertTriangle className="mt-px h-3.5 w-3.5 shrink-0 text-warning" aria-hidden />
          )}
          {status === "warning" ? q.nearLimit : plan === "free" ? q.exceededFree : q.exceededPaid}
        </p>
      )}
      {plansLink}
    </Card>
  );
}
