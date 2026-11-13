"use client";

import { useEffect, useId, useRef, useState } from "react";
import { Search, UserRound } from "lucide-react";
import { Input } from "@/components/ui/input";
import { useMessages } from "@/components/i18n/i18n-provider";
import type { Customer, Environment } from "@/lib/types";
import { formatCuit } from "@/lib/utils";

/**
 * Search box over the customers invoiced before: typing a name or a CUIT lists the matches, and picking one
 * hands it to the form. It only searches once there are two characters, and waits for the typing to pause.
 */
export function CustomerPicker({ environment, onPick }: { environment: Environment; onPick: (customer: Customer) => void }) {
  const { t } = useMessages();
  const m = t.invoices.newInvoice;
  const listId = useId();
  const [query, setQuery] = useState("");
  const [results, setResults] = useState<Customer[] | null>(null);
  const [open, setOpen] = useState(false);
  const [active, setActive] = useState(0);
  const box = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const text = query.trim();
    if (text.length < 2) return;
    const controller = new AbortController();
    const timer = setTimeout(async () => {
      try {
        const params = new URLSearchParams({ environment, q: text, limit: "8" });
        const response = await fetch(`/api/internal/dashboard/customers?${params}`, { signal: controller.signal });
        if (!response.ok) return;
        setResults((await response.json()) as Customer[]);
        setActive(0);
        setOpen(true);
      } catch {
        // A failed search just shows nothing: the customer can still be typed in
      }
    }, 200);
    return () => {
      clearTimeout(timer);
      controller.abort();
    };
  }, [query, environment]);

  useEffect(() => {
    const close = (event: MouseEvent) => {
      if (box.current && !box.current.contains(event.target as Node)) setOpen(false);
    };
    document.addEventListener("mousedown", close);
    return () => document.removeEventListener("mousedown", close);
  }, []);

  function pick(customer: Customer) {
    onPick(customer);
    setQuery("");
    setResults(null);
    setOpen(false);
  }

  const shown = query.trim().length >= 2 ? results : null;

  return (
    <div ref={box} className="relative">
      <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-subtle" aria-hidden />
      <Input
        role="combobox"
        aria-expanded={open && shown !== null}
        aria-controls={listId}
        aria-label={m.pickCustomer}
        placeholder={m.pickCustomerPlaceholder}
        className="pl-9"
        value={query}
        onChange={(e) => setQuery(e.target.value)}
        onFocus={() => shown && setOpen(true)}
        onKeyDown={(e) => {
          if (!shown || shown.length === 0) return;
          if (e.key === "ArrowDown") {
            e.preventDefault();
            setActive((i) => Math.min(i + 1, shown.length - 1));
          } else if (e.key === "ArrowUp") {
            e.preventDefault();
            setActive((i) => Math.max(i - 1, 0));
          } else if (e.key === "Enter" && open) {
            e.preventDefault();
            pick(shown[active]);
          } else if (e.key === "Escape") {
            setOpen(false);
          }
        }}
      />
      {open && shown && (
        <ul
          id={listId}
          role="listbox"
          className="absolute inset-x-0 top-full z-20 mt-1 max-h-72 overflow-y-auto rounded-md border border-border bg-surface p-1 shadow-2xl"
        >
          {shown.length === 0 ? (
            <li className="px-3 py-2 text-[13px] text-muted">{m.noCustomers}</li>
          ) : (
            shown.map((customer, index) => (
              <li
                key={`${customer.document_type}-${customer.document_number}`}
                role="option"
                aria-selected={index === active}
                onMouseEnter={() => setActive(index)}
                onMouseDown={(e) => {
                  e.preventDefault();
                  pick(customer);
                }}
                className={`flex cursor-pointer items-start gap-2.5 rounded px-3 py-2 ${index === active ? "bg-surface-raised" : ""}`}
              >
                <UserRound className="mt-0.5 h-4 w-4 shrink-0 text-subtle" aria-hidden />
                <span className="min-w-0">
                  <span className="block truncate text-[13px] text-foreground">{customer.name ?? t.customers.noName}</span>
                  <span className="block truncate text-xs text-muted">
                    <span className="uppercase">{customer.document_type}</span>{" "}
                    {customer.document_type === "dni" ? customer.document_number : formatCuit(customer.document_number)}
                    {customer.email ? ` · ${customer.email}` : ""}
                  </span>
                </span>
              </li>
            ))
          )}
        </ul>
      )}
    </div>
  );
}
