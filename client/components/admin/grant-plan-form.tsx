"use client";

import { useActionState } from "react";
import { grantPlan } from "@/app/admin-actions";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { useMessages } from "@/components/i18n/i18n-provider";

/** Gives Starter or Pro until a date; the nightly job takes it back to Free afterwards. */
export function GrantPlanForm({ id, defaultUntil, minDate }: { id: string; defaultUntil: string; minDate: string }) {
  const { t } = useMessages();
  const d = t.admin.detail;
  const [state, save, saving] = useActionState(grantPlan, undefined);
  return (
    <form action={save} className="flex flex-col gap-1.5">
      <input type="hidden" name="id" value={id} />
      <p className="text-[13px] font-medium">{d.grantTitle}</p>
      <div className="flex flex-wrap items-center gap-1.5">
        <select
          name="plan"
          defaultValue="starter"
          aria-label={d.plan}
          className="h-8 rounded-md border border-border bg-background px-2 text-[13px] text-foreground"
        >
          <option value="starter">{t.marketing.pricing.plans.starter.name}</option>
          <option value="pro">{t.marketing.pricing.plans.pro.name}</option>
        </select>
        <Input
          name="until"
          type="date"
          required
          min={minDate}
          defaultValue={defaultUntil}
          aria-label={t.admin.billing.columns.until}
          aria-invalid={state?.field === "until" ? true : undefined}
          className="h-8 w-40 text-[13px]"
        />
        <Button type="submit" variant="secondary" size="sm" disabled={saving}>
          {saving ? d.granting : d.grant}
        </Button>
      </div>
      <p className="text-xs text-subtle">{d.grantHelp}</p>
      {state?.error && (
        <p role="alert" className="text-[12px] text-critical">
          {state.error}
        </p>
      )}
    </form>
  );
}
