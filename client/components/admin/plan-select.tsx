"use client";

import { useActionState, useState } from "react";
import { changePlan } from "@/app/admin-actions";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { useMessages } from "@/components/i18n/i18n-provider";
import { PLAN_CODES, type PlanCode } from "@/lib/plans";

/**
 * Changes a company's plan by hand, until subscriptions are paid online. The enterprise plan takes an
 * optional custom quota. The backend audits every change.
 */
export function PlanSelect({
  id,
  name,
  plan,
  quota,
}: {
  id: string;
  name: string;
  plan: PlanCode;
  quota: number;
}) {
  const { t } = useMessages();
  const a = t.admin.actions;
  const [selected, setSelected] = useState<PlanCode>(plan);
  const [state, save, saving] = useActionState(changePlan, undefined);

  return (
    <form action={save} className="flex flex-col gap-1.5">
      <input type="hidden" name="id" value={id} />
      <div className="flex flex-wrap items-center gap-1.5">
        <select
          name="plan"
          value={selected}
          onChange={(e) => setSelected(e.target.value as PlanCode)}
          aria-label={a.planLabel(name)}
          className="h-8 rounded-md border border-border bg-background px-2 text-[13px] text-foreground"
        >
          {PLAN_CODES.map((code) => (
            <option key={code} value={code}>
              {t.marketing.pricing.plans[code].name}
            </option>
          ))}
        </select>
        {selected === "enterprise" && (
          <Input
            name="custom_monthly_quota"
            type="number"
            min={1}
            defaultValue={plan === "enterprise" ? quota : undefined}
            placeholder={a.customQuotaPlaceholder}
            aria-label={a.customQuotaLabel(name)}
            className="h-8 w-24 text-[13px]"
          />
        )}
        <Button type="submit" variant="secondary" size="sm" disabled={saving}>
          {saving ? a.savingPlan : a.savePlan}
        </Button>
      </div>
      {state?.error && (
        <p role="alert" className="text-[12px] text-critical">
          {state.error}
        </p>
      )}
    </form>
  );
}
