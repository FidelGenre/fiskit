"use client";

import { useActionState, useState } from "react";
import { removeCompany } from "@/app/admin-actions";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { useMessages } from "@/components/i18n/i18n-provider";
import type { AdminRemoval } from "@/lib/types";

/**
 * Deletes the company, or closes it when it has real invoices or payments. The button only works once
 * the admin typed the company's name.
 */
export function RemoveCompany({ id, name, removal }: { id: string; name: string; removal: AdminRemoval }) {
  const { t } = useMessages();
  const d = t.admin.detail;
  const [typed, setTyped] = useState("");
  const [state, remove, removing] = useActionState(removeCompany, undefined);
  const matches = typed.trim().toLowerCase() === name.trim().toLowerCase();
  return (
    <form action={remove} className="flex flex-col gap-2">
      <input type="hidden" name="id" value={id} />
      <p className="text-sm font-medium">{removal === "deleted" ? d.removeTitleDeleted : d.removeTitleClosed}</p>
      <p className="max-w-2xl text-[13px] leading-relaxed text-muted">
        {removal === "deleted" ? d.removeHelpDeleted : d.removeHelpClosed}
      </p>
      <label className="mt-1 text-xs text-subtle" htmlFor="remove-confirmation">
        {d.confirmLabel(name)}
      </label>
      <div className="flex flex-wrap items-center gap-2">
        <Input
          id="remove-confirmation"
          name="confirmation"
          autoComplete="off"
          value={typed}
          onChange={(e) => setTyped(e.target.value)}
          aria-invalid={state?.field === "confirmation" ? true : undefined}
          className="h-8 w-64 text-[13px]"
        />
        <Button type="submit" variant="danger" size="sm" disabled={!matches || removing}>
          {removing ? d.removing : removal === "deleted" ? d.remove : d.close}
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
