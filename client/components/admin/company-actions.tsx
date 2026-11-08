"use client";

import { useActionState, useState } from "react";
import { reactivateCompany, suspendCompany } from "@/app/admin-actions";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { useMessages } from "@/components/i18n/i18n-provider";

/**
 * Suspending asks for a reason, which is kept in the audit log. It cuts the company's access to the
 * dashboard and the API immediately.
 */
export function CompanyActions({ id, name, suspended }: { id: string; name: string; suspended: boolean }) {
  const [askingReason, setAskingReason] = useState(false);
  const { t } = useMessages();
  const [suspendState, suspend, suspending] = useActionState(suspendCompany, undefined);
  const [reactivateState, reactivate, reactivating] = useActionState(reactivateCompany, undefined);
  const error = suspendState?.error ?? reactivateState?.error;

  if (suspended) {
    return (
      <form action={reactivate} className="flex flex-col items-end gap-1">
        <input type="hidden" name="id" value={id} />
        <Button type="submit" variant="secondary" size="sm" disabled={reactivating}>
          {reactivating ? t.admin.actions.reactivating : t.admin.actions.reactivate}
        </Button>
        {error && <p role="alert" className="text-[12px] text-critical">{error}</p>}
      </form>
    );
  }

  if (!askingReason) {
    return (
      <Button type="button" variant="danger" size="sm" onClick={() => setAskingReason(true)}>
        {t.admin.actions.suspend}
      </Button>
    );
  }

  return (
    <form action={suspend} className="flex flex-col items-end gap-1.5">
      <input type="hidden" name="id" value={id} />
      <Input
        name="reason"
        required
        minLength={3}
        maxLength={500}
        autoFocus
        placeholder={t.admin.actions.reasonPlaceholder}
        aria-label={t.admin.actions.reasonLabel(name)}
        aria-invalid={suspendState?.field === "reason" ? true : undefined}
        className="h-8 w-56 text-[13px]"
      />
      <div className="flex gap-1.5">
        <Button type="button" variant="ghost" size="sm" onClick={() => setAskingReason(false)}>
          {t.common.cancel}
        </Button>
        <Button type="submit" variant="danger" size="sm" disabled={suspending}>
          {suspending ? t.admin.actions.suspending : t.admin.actions.confirm}
        </Button>
      </div>
      {error && <p role="alert" className="text-[12px] text-critical">{error}</p>}
    </form>
  );
}
