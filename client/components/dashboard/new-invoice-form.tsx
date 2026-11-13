"use client";

import { useMemo, useState, type FormEvent } from "react";
import Link from "next/link";
import {
  CheckCircle2,
  Clock,
  Download,
  Loader2,
  Plus,
  Search,
  Trash2,
  XCircle,
} from "lucide-react";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import { Input, Label } from "@/components/ui/input";
import { useMessages } from "@/components/i18n/i18n-provider";
import type { ApiError, Customer, Environment } from "@/lib/types";
import { CustomerPicker } from "@/components/dashboard/customer-picker";
import { cn } from "@/lib/utils";

const SELECT =
  "mt-2 h-9 w-full rounded-md border border-border bg-background px-3 text-sm text-foreground";
const RATES = ["21", "10.5", "27", "5", "2.5", "0"] as const;

type VoucherType = "invoice_a" | "invoice_b" | "invoice_c";
type CustomerKind = "final_consumer" | "cuit" | "dni";
type Line = { description: string; quantity: string; price: string };
/** An invoice to start from ("Repeat" or "Fix and retry"): what is copied besides the customer. */
export type InvoiceCopy = {
  voucher: string;
  type: "invoice_a" | "invoice_b" | "invoice_c";
  finalConsumer: boolean;
  concept: "products" | "services";
  lines: { description: string; quantity: string; price: string }[];
  rate: string | null;
  notes: string | null;
  collect: boolean;
};

/** The issuer's VAT condition from the company details; null if they were never filled in. */
type IssuerCondition = "monotributo" | "registered" | "exempt" | null;

type Outcome =
  | {
      kind: "issued";
      id: string;
      voucher: string;
      cae: string;
      email: string | null;
      followed: boolean;
    }
  | { kind: "pending" }
  | { kind: "rejected"; message: string; reasons: string[]; inactive: boolean };

type InvoiceAnswer = {
  id: string;
  status: string;
  voucher_type: string;
  point_of_sale: number;
  number: number | null;
  cae: string | null;
};

/** "1.234,50", "1234.5" or "1234,5" → 1234.5; NaN if it is not a number. */
function parseAmount(text: string) {
  const clean = text.trim().replace(/\s|\$/g, "");
  if (!clean) return NaN;
  const normalized = clean.includes(",")
    ? clean.replace(/\./g, "").replace(",", ".")
    : clean;
  return /^\d+(\.\d+)?$/.test(normalized) ? Number(normalized) : NaN;
}

const round = (value: number) => Math.round(value * 100) / 100;

function money(value: number, locale: string) {
  return `$ ${value.toLocaleString(locale === "es" ? "es-AR" : "en-US", { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;
}

function addDays(date: string, days: number) {
  const d = new Date(`${date}T12:00:00Z`);
  d.setUTCDate(d.getUTCDate() + days);
  return d.toISOString().slice(0, 10);
}

function newKey() {
  return typeof crypto !== "undefined" && "randomUUID" in crypto
    ? `dashboard-${crypto.randomUUID()}`
    : `dashboard-${Date.now()}-${Math.random().toString(36).slice(2)}`;
}

/**
 * A hand-made invoice from the dashboard: the customer (looked up in ARCA by CUIT), the lines, VAT when the
 * voucher has it, the service period for services, and whether the company collects it later. It issues
 * through the same flow as the API, with an idempotency key per form so a double click never issues twice.
 */
export function NewInvoiceForm({
  environment,
  issuer,
  activityStart = null,
  today,
  initialCustomer = null,
  copy = null,
}: {
  environment: Environment;
  issuer: IssuerCondition;
  /** The company's start of activities, YYYY-MM-DD: ARCA rejects services billed for days before it. */
  activityStart?: string | null;
  /** Today in Argentina, YYYY-MM-DD. */
  today: string;
  /** A customer to start with, from the contacts book's "Invoice them". */
  initialCustomer?: Customer | null;
  /** An invoice to copy, with its customer passed as initialCustomer. */
  copy?: InvoiceCopy | null;
}) {
  const { t, locale } = useMessages();
  const m = t.invoices.newInvoice;
  const onlyC = issuer === "monotributo" || issuer === "exempt";

  const letterFor = (vatConditionId: number): VoucherType =>
    [1, 6].includes(vatConditionId) ? "invoice_a" : "invoice_b";
  const [type, setType] = useState<VoucherType>(
    onlyC
      ? "invoice_c"
      : copy
        ? copy.type
        : issuer === "registered"
          ? initialCustomer
            ? letterFor(initialCustomer.vat_condition_id)
            : "invoice_b"
          : "invoice_c",
  );
  const [customerKind, setCustomerKind] = useState<CustomerKind>(
    copy?.finalConsumer
      ? "final_consumer"
      : initialCustomer?.document_type === "dni"
        ? "dni"
        : "cuit",
  );
  const [cuit, setCuit] = useState(
    initialCustomer && initialCustomer.document_type !== "dni"
      ? initialCustomer.document_number
      : "",
  );
  const [dni, setDni] = useState(
    initialCustomer?.document_type === "dni"
      ? initialCustomer.document_number
      : "",
  );
  const [name, setName] = useState(initialCustomer?.name ?? "");
  const [address, setAddress] = useState(initialCustomer?.address ?? "");
  const [vatCondition, setVatCondition] = useState(
    initialCustomer && initialCustomer.document_type !== "dni"
      ? String(initialCustomer.vat_condition_id)
      : "",
  );
  const [email, setEmail] = useState(initialCustomer?.email ?? "");

  /** Fills the customer fields from someone invoiced before. */
  function applyCustomer(customer: Customer) {
    const isDni = customer.document_type === "dni";
    setCustomerKind(isDni ? "dni" : "cuit");
    setCuit(isDni ? "" : customer.document_number);
    setDni(isDni ? customer.document_number : "");
    setName(customer.name ?? "");
    setAddress(customer.address ?? "");
    setVatCondition(isDni ? "" : String(customer.vat_condition_id));
    setEmail(customer.email ?? "");
    setLookup("idle");
    setError(null);
    if (issuer === "registered") setType(letterFor(customer.vat_condition_id));
  }
  const [lookup, setLookup] = useState<"idle" | "loading" | "failed">("idle");
  const [concept, setConcept] = useState<"products" | "services">(
    copy?.concept ?? "services",
  );
  // The month so far, but never before the start of activities (ARCA error 10000)
  const [periodFrom, setPeriodFrom] = useState(() => {
    const monthStart = `${today.slice(0, 8)}01`;
    return activityStart && activityStart > monthStart && activityStart <= today
      ? activityStart
      : monthStart;
  });
  const [periodTo, setPeriodTo] = useState(today);
  const [paymentDue, setPaymentDue] = useState(addDays(today, 10));
  const [lines, setLines] = useState<Line[]>(
    copy?.lines.length
      ? copy.lines
      : [{ description: "", quantity: "1", price: "" }],
  );
  const [rate, setRate] = useState<(typeof RATES)[number]>(
    (RATES as readonly string[]).includes(copy?.rate ?? "")
      ? (copy!.rate as (typeof RATES)[number])
      : "21",
  );
  const [notes, setNotes] = useState(copy?.notes ?? "");
  const [collect, setCollect] = useState(copy?.collect ?? false);
  const [dueDate, setDueDate] = useState(addDays(today, 10));
  const [autoRemind, setAutoRemind] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [sending, setSending] = useState(false);
  const [outcome, setOutcome] = useState<Outcome | null>(null);
  const [idempotencyKey, setIdempotencyKey] = useState(newKey);

  const itemizesVat = type !== "invoice_c";
  // Type A shows prices without VAT, like the voucher itself; B and C with VAT included
  const pricesWithoutVat = type === "invoice_a";

  const totals = useMemo(() => {
    const sum = round(
      lines.reduce((total, line) => {
        const quantity = parseAmount(line.quantity || "1");
        const price = parseAmount(line.price);
        return Number.isFinite(quantity) && Number.isFinite(price)
          ? total + round(quantity * price)
          : total;
      }, 0),
    );
    const percentage = Number(rate) / 100;
    if (!itemizesVat) return { net: sum, vat: 0, total: sum };
    if (pricesWithoutVat) {
      const vat = round(sum * percentage);
      return { net: sum, vat, total: round(sum + vat) };
    }
    const net = round(sum / (1 + percentage));
    return { net, vat: round(sum - net), total: sum };
  }, [lines, rate, itemizesVat, pricesWithoutVat]);

  async function lookUp() {
    const digits = cuit.replace(/\D/g, "");
    if (digits.length !== 11) {
      setError(m.errors.cuit);
      return;
    }
    setError(null);
    setLookup("loading");
    try {
      const response = await fetch(
        `/api/internal/documents/taxpayers/${digits}`,
      );
      if (!response.ok) throw new Error();
      const taxpayer = (await response.json()) as {
        name: string;
        receiver_vat_condition_id: number;
        voucher_letter_for_registered_issuer: "A" | "B";
        address: {
          street: string | null;
          city: string | null;
          province: string | null;
        } | null;
      };
      setName(taxpayer.name);
      setVatCondition(String(taxpayer.receiver_vat_condition_id));
      if (taxpayer.address) {
        setAddress(
          [
            taxpayer.address.street,
            taxpayer.address.city,
            taxpayer.address.province,
          ]
            .filter(Boolean)
            .join(", "),
        );
      }
      if (issuer === "registered")
        setType(
          taxpayer.voucher_letter_for_registered_issuer === "A"
            ? "invoice_a"
            : "invoice_b",
        );
      setLookup("idle");
    } catch {
      setLookup("failed");
    }
  }

  function updateLine(index: number, patch: Partial<Line>) {
    setLines((current) =>
      current.map((line, i) => (i === index ? { ...line, ...patch } : line)),
    );
  }

  /** The request body, or an error message to show. */
  function build(): { body: unknown } | { error: string } {
    const items = lines
      .map((line) => ({
        description: line.description.trim(),
        quantity: parseAmount(line.quantity || "1"),
        price: parseAmount(line.price),
      }))
      .filter((line) => line.description || Number.isFinite(line.price));
    if (
      items.length === 0 ||
      items.some(
        (line) =>
          !line.description ||
          !Number.isFinite(line.price) ||
          !Number.isFinite(line.quantity) ||
          line.quantity <= 0,
      ) ||
      totals.total <= 0
    ) {
      return { error: m.errors.total };
    }
    let receiver: Record<string, unknown> | undefined;
    if (customerKind === "cuit") {
      const digits = cuit.replace(/\D/g, "");
      if (digits.length !== 11) return { error: m.errors.cuit };
      if (!name.trim()) return { error: m.errors.name };
      if (!vatCondition) return { error: m.errors.vatCondition };
      receiver = {
        document_type: "cuit",
        document_number: Number(digits),
        vat_condition_id: Number(vatCondition),
      };
    } else if (customerKind === "dni") {
      const digits = dni.replace(/\D/g, "");
      if (digits.length < 7 || digits.length > 8)
        return { error: m.errors.dni };
      if (!name.trim()) return { error: m.errors.name };
      receiver = { document_type: "dni", document_number: Number(digits) };
    } else if (email.trim() || name.trim()) {
      receiver = { document_type: "final_consumer" };
    }
    if (receiver) {
      if (name.trim()) receiver.name = name.trim();
      if (address.trim()) receiver.address = address.trim();
      if (email.trim()) receiver.email = email.trim();
    }
    if (concept === "services" && periodTo < periodFrom)
      return { error: m.errors.period };
    if (collect && autoRemind && !dueDate) return { error: m.errors.dueDate };

    const amounts: Record<string, unknown> = { total: totals.total };
    let breakdown: unknown[] | undefined;
    if (itemizesVat) {
      // Explicit amounts, so ARCA gets exactly the net and VAT shown on screen
      amounts.net = totals.net;
      amounts.vat = totals.vat;
      breakdown = [{ rate, taxable_base: totals.net, amount: totals.vat }];
    }
    const invoice: Record<string, unknown> = {
      voucher_type: type,
      concept,
      amounts,
      items: items.map((line) => ({
        description: line.description,
        quantity: line.quantity,
        unit_price: line.price,
      })),
    };
    if (breakdown) invoice.vat_breakdown = breakdown;
    if (receiver) invoice.receiver = receiver;
    if (concept === "services")
      invoice.service_period = {
        from: periodFrom,
        to: periodTo,
        payment_due_date: paymentDue,
      };
    if (notes.trim()) invoice.notes = notes.trim();
    return {
      body: {
        invoice,
        collection: collect
          ? {
              due_date: dueDate || null,
              auto_remind: autoRemind && Boolean(email.trim()),
            }
          : null,
      },
    };
  }

  async function submit(event: FormEvent) {
    event.preventDefault();
    const built = build();
    if ("error" in built) {
      setError(built.error);
      return;
    }
    setSending(true);
    setError(null);
    try {
      const response = await fetch(
        `/api/internal/dashboard/invoices?environment=${environment}`,
        {
          method: "POST",
          headers: {
            "content-type": "application/json",
            "idempotency-key": idempotencyKey,
          },
          body: JSON.stringify(built.body),
        },
      );
      const body = await response.json();
      if (response.status === 200) {
        const invoice = body as InvoiceAnswer;
        const letter = invoice.voucher_type.slice(-1).toUpperCase();
        const number = `${String(invoice.point_of_sale).padStart(4, "0")}-${String(invoice.number).padStart(8, "0")}`;
        setOutcome({
          kind: "issued",
          id: invoice.id,
          voucher: `${t.invoices.kinds.invoice} ${letter} ${number}`,
          cae: invoice.cae ?? "",
          email: email.trim() || null,
          followed: collect,
        });
      } else if (response.status === 202) {
        setOutcome({ kind: "pending" });
      } else {
        const failure = (body as ApiError).error as ApiError["error"] & {
          authority_errors?: { code: number; message: string }[];
        };
        if (failure.code === "invoice_rejected") {
          setOutcome({
            kind: "rejected",
            message: failure.message,
            reasons: (failure.authority_errors ?? []).map(
              (reason) => `${reason.code}: ${reason.message}`,
            ),
            // 10000: the issuer was not registered on some day of the billed period
            inactive:
              concept === "services" &&
              (failure.authority_errors ?? []).some(
                (reason) => reason.code === 10000,
              ),
          });
          // A rejected invoice can be fixed and sent again: that is a new invoice
          setIdempotencyKey(newKey());
        } else {
          setError(failure.message);
        }
      }
    } catch {
      setError(t.common.serverUnreachableShort);
    } finally {
      setSending(false);
    }
  }

  function another() {
    setOutcome(null);
    setIdempotencyKey(newKey());
    setCuit("");
    setDni("");
    setName("");
    setAddress("");
    setVatCondition("");
    setEmail("");
    setLines([{ description: "", quantity: "1", price: "" }]);
    setNotes("");
    setCollect(false);
    setAutoRemind(false);
  }

  if (outcome && outcome.kind !== "rejected") {
    return (
      <Card className="flex flex-col items-start gap-4 p-6" role="status">
        {outcome.kind === "issued" ? (
          <>
            <div className="flex items-start gap-3">
              <CheckCircle2
                className="mt-0.5 h-5 w-5 shrink-0 text-good"
                aria-hidden
              />
              <div>
                <p className="font-medium">{m.issued}</p>
                <p className="mt-1 font-mono text-[13px] text-muted">
                  {m.issuedDetail(outcome.voucher, outcome.cae)}
                </p>
                {outcome.email && (
                  <p className="mt-2 text-[13px] text-muted">
                    {m.emailed(outcome.email)}
                  </p>
                )}
                {outcome.followed && (
                  <p className="mt-1 text-[13px] text-muted">{m.followed}</p>
                )}
              </div>
            </div>
            <div className="flex flex-wrap gap-2">
              <a
                href={`/api/internal/documents/invoices/${outcome.id}/pdf?environment=${environment}`}
                target="_blank"
                rel="noopener"
                className="inline-flex h-9 items-center gap-2 rounded-md border border-border px-4 text-sm text-foreground hover:border-border-strong"
              >
                <Download className="h-4 w-4" aria-hidden />
                {m.viewPdf}
              </a>
              <Button type="button" variant="secondary" onClick={another}>
                {m.another}
              </Button>
              <Link
                href="/dashboard/invoices"
                className="inline-flex h-9 items-center px-3 text-sm text-muted hover:text-foreground"
              >
                {m.goToList}
              </Link>
            </div>
          </>
        ) : (
          <>
            <div className="flex items-start gap-3">
              <Clock
                className="mt-0.5 h-5 w-5 shrink-0 text-warning"
                aria-hidden
              />
              <p className="text-sm">{m.pending}</p>
            </div>
            <Link
              href="/dashboard/invoices"
              className="text-sm text-foreground underline-offset-4 hover:underline"
            >
              {m.goToList}
            </Link>
          </>
        )}
      </Card>
    );
  }

  return (
    <form onSubmit={submit} noValidate className="flex flex-col gap-5">
      {copy && (
        <p className="rounded-md border border-border bg-surface px-4 py-3 text-[13px] text-muted">
          {t.invoices.fromInvoice(copy.voucher)}
        </p>
      )}
      {environment === "test" && (
        <p className="rounded-md border border-warning/30 bg-warning/10 px-4 py-3 text-[13px] text-foreground">
          {m.testNotice}
        </p>
      )}

      {/* Voucher type */}
      <Card className="p-5">
        <Label htmlFor="ni-type">{m.voucherType}</Label>
        <select
          id="ni-type"
          className={cn(SELECT, "sm:max-w-xs")}
          value={type}
          disabled={onlyC}
          onChange={(e) => setType(e.target.value as VoucherType)}
        >
          {(onlyC
            ? (["invoice_c"] as const)
            : issuer === "registered"
              ? (["invoice_a", "invoice_b"] as const)
              : (["invoice_c", "invoice_b", "invoice_a"] as const)
          ).map((value) => (
            <option key={value} value={value}>
              {m.types[value]}
            </option>
          ))}
        </select>
        <p className="mt-2 text-xs text-subtle">
          {onlyC ? (
            m.typeHelpMonotributo
          ) : issuer === "registered" ? (
            m.typeHelpRegistered
          ) : (
            <>
              {m.typeHelpMissing}{" "}
              <Link
                href="/dashboard/company#invoice-details"
                className="text-foreground underline-offset-4 hover:underline"
              >
                {m.typeHelpMissingLink}
              </Link>
            </>
          )}
        </p>
      </Card>

      {/* Customer */}
      <Card className="flex flex-col gap-4 p-5">
        <div>
          <Label>{m.pickCustomer}</Label>
          <div className="mt-2">
            <CustomerPicker environment={environment} onPick={applyCustomer} />
          </div>
        </div>
        <fieldset>
          <legend className="text-[13px] font-medium">{m.customer}</legend>
          <div
            className="mt-2 inline-flex rounded-md border border-border p-0.5"
            role="radiogroup"
          >
            {(["cuit", "dni", "final_consumer"] as const).map((kind) => (
              <button
                key={kind}
                type="button"
                role="radio"
                aria-checked={customerKind === kind}
                onClick={() => {
                  setCustomerKind(kind);
                  setError(null);
                }}
                className={cn(
                  "h-8 rounded px-3 text-[13px] transition-colors",
                  customerKind === kind
                    ? "bg-surface-raised text-foreground"
                    : "text-muted hover:text-foreground",
                )}
              >
                {m.customerKinds[kind]}
              </button>
            ))}
          </div>
        </fieldset>

        {customerKind === "cuit" && (
          <div>
            <Label htmlFor="ni-cuit">{m.cuit}</Label>
            <div className="mt-2 flex gap-2 sm:max-w-md">
              <Input
                id="ni-cuit"
                inputMode="numeric"
                placeholder="30-71234567-8"
                value={cuit}
                onChange={(e) => setCuit(e.target.value)}
                onBlur={() =>
                  cuit.replace(/\D/g, "").length === 11 && !name && lookUp()
                }
              />
              <Button
                type="button"
                variant="secondary"
                onClick={lookUp}
                disabled={lookup === "loading"}
                className="shrink-0"
              >
                {lookup === "loading" ? (
                  <Loader2 className="h-4 w-4 animate-spin" aria-hidden />
                ) : (
                  <Search className="h-4 w-4" aria-hidden />
                )}
                {lookup === "loading" ? m.lookingUp : m.lookup}
              </Button>
            </div>
            {lookup === "failed" && (
              <p className="mt-2 text-xs text-warning">{m.lookupFailed}</p>
            )}
          </div>
        )}
        {customerKind === "dni" && (
          <div className="sm:max-w-xs">
            <Label htmlFor="ni-dni">{m.dni}</Label>
            <Input
              id="ni-dni"
              inputMode="numeric"
              className="mt-2"
              value={dni}
              onChange={(e) => setDni(e.target.value)}
            />
          </div>
        )}

        <div className="grid gap-4 sm:grid-cols-2">
          <div>
            <Label htmlFor="ni-name">{m.name}</Label>
            <Input
              id="ni-name"
              className="mt-2"
              maxLength={200}
              value={name}
              onChange={(e) => setName(e.target.value)}
            />
          </div>
          {customerKind === "cuit" ? (
            <div>
              <Label htmlFor="ni-vat">{m.vatCondition}</Label>
              <select
                id="ni-vat"
                className={SELECT}
                value={vatCondition}
                onChange={(e) => setVatCondition(e.target.value)}
              >
                <option value="" disabled>
                  —
                </option>
                {(["1", "6", "4", "5"] as const).map((id) => (
                  <option key={id} value={id}>
                    {m.vatConditions[id]}
                  </option>
                ))}
              </select>
            </div>
          ) : (
            <div />
          )}
          <div>
            <Label htmlFor="ni-address">{m.address}</Label>
            <Input
              id="ni-address"
              className="mt-2"
              maxLength={300}
              value={address}
              onChange={(e) => setAddress(e.target.value)}
            />
          </div>
          <div>
            <Label htmlFor="ni-email">{m.email}</Label>
            <Input
              id="ni-email"
              type="email"
              inputMode="email"
              autoComplete="off"
              placeholder="cliente@ejemplo.com"
              className="mt-2"
              maxLength={254}
              value={email}
              onChange={(e) => setEmail(e.target.value)}
            />
            <p className="mt-2 text-xs text-subtle">{m.emailHelp}</p>
          </div>
        </div>
      </Card>

      {/* What is invoiced */}
      <Card className="flex flex-col gap-4 p-5">
        <div className="grid gap-4 sm:grid-cols-4">
          <div>
            <Label htmlFor="ni-concept">{m.concept}</Label>
            <select
              id="ni-concept"
              className={SELECT}
              value={concept}
              onChange={(e) =>
                setConcept(e.target.value as "products" | "services")
              }
            >
              <option value="services">{m.concepts.services}</option>
              <option value="products">{m.concepts.products}</option>
            </select>
          </div>
          {concept === "services" && (
            <>
              <div>
                <Label htmlFor="ni-from">{m.periodFrom}</Label>
                <Input
                  id="ni-from"
                  type="date"
                  className="mt-2"
                  value={periodFrom}
                  onChange={(e) => setPeriodFrom(e.target.value)}
                />
              </div>
              <div>
                <Label htmlFor="ni-to">{m.periodTo}</Label>
                <Input
                  id="ni-to"
                  type="date"
                  className="mt-2"
                  value={periodTo}
                  onChange={(e) => setPeriodTo(e.target.value)}
                />
              </div>
              <div>
                <Label htmlFor="ni-due">{m.paymentDue}</Label>
                <Input
                  id="ni-due"
                  type="date"
                  className="mt-2"
                  min={today}
                  value={paymentDue}
                  onChange={(e) => {
                    setPaymentDue(e.target.value);
                    setDueDate(e.target.value);
                  }}
                />
              </div>
            </>
          )}
        </div>

        <div>
          <p className="text-[13px] font-medium">{m.items}</p>
          <div className="mt-2 flex flex-col gap-2">
            {lines.map((line, index) => (
              <div
                key={index}
                className="grid grid-cols-[4.5rem_minmax(0,1fr)_2rem] items-center gap-2 sm:grid-cols-[minmax(0,1fr)_4.5rem_8rem_2rem]"
              >
                <Input
                  aria-label={m.lineDescription}
                  placeholder={m.descriptionPlaceholder}
                  className="col-span-3 sm:col-span-1"
                  maxLength={300}
                  value={line.description}
                  onChange={(e) =>
                    updateLine(index, { description: e.target.value })
                  }
                />
                <Input
                  aria-label={m.quantity}
                  inputMode="decimal"
                  className="text-right"
                  value={line.quantity}
                  onChange={(e) =>
                    updateLine(index, { quantity: e.target.value })
                  }
                />
                <Input
                  aria-label={m.unitPrice}
                  inputMode="decimal"
                  placeholder="0,00"
                  className="text-right"
                  value={line.price}
                  onChange={(e) => updateLine(index, { price: e.target.value })}
                />
                <button
                  type="button"
                  aria-label={m.removeItem}
                  disabled={lines.length === 1}
                  onClick={() =>
                    setLines((current) => current.filter((_, i) => i !== index))
                  }
                  className="grid h-8 w-8 place-items-center rounded-md text-subtle hover:text-foreground disabled:opacity-30"
                >
                  <Trash2 className="h-4 w-4" aria-hidden />
                </button>
              </div>
            ))}
          </div>
          <div className="mt-2 flex flex-wrap items-center justify-between gap-2">
            <Button
              type="button"
              variant="ghost"
              size="sm"
              onClick={() =>
                setLines((current) => [
                  ...current,
                  { description: "", quantity: "1", price: "" },
                ])
              }
            >
              <Plus className="h-3.5 w-3.5" aria-hidden />
              {m.addItem}
            </Button>
            {itemizesVat && (
              <span className="text-xs text-subtle">
                {pricesWithoutVat ? m.pricesWithoutVat : m.pricesWithVat}
              </span>
            )}
          </div>
        </div>

        <div className="flex flex-col gap-3 border-t border-border pt-4 sm:flex-row sm:items-end sm:justify-between">
          {itemizesVat ? (
            <div className="sm:w-48">
              <Label htmlFor="ni-rate">{m.vatRate}</Label>
              <select
                id="ni-rate"
                className={SELECT}
                value={rate}
                onChange={(e) =>
                  setRate(e.target.value as (typeof RATES)[number])
                }
              >
                {RATES.map((value) => (
                  <option key={value} value={value}>
                    {value.replace(".", ",")} %
                  </option>
                ))}
              </select>
            </div>
          ) : (
            <span />
          )}
          <dl className="grid min-w-[14rem] grid-cols-[1fr_auto] gap-x-6 gap-y-1 text-sm">
            {itemizesVat && (
              <>
                <dt className="text-muted">{m.net}</dt>
                <dd className="text-right font-mono tabular-nums">
                  {money(totals.net, locale)}
                </dd>
                <dt className="text-muted">
                  {m.vat} {rate.replace(".", ",")} %
                </dt>
                <dd className="text-right font-mono tabular-nums">
                  {money(totals.vat, locale)}
                </dd>
              </>
            )}
            <dt className="font-medium">{m.total}</dt>
            <dd className="text-right font-mono text-base font-semibold tabular-nums">
              {money(totals.total, locale)}
            </dd>
          </dl>
        </div>

        <div>
          <Label htmlFor="ni-notes">{m.notes}</Label>
          <Input
            id="ni-notes"
            className="mt-2"
            maxLength={1000}
            value={notes}
            onChange={(e) => setNotes(e.target.value)}
          />
          <p className="mt-2 text-xs text-subtle">{m.notesHelp}</p>
        </div>
      </Card>

      {/* Collected later */}
      <Card className="flex flex-col gap-3 p-5">
        <label className="flex cursor-pointer items-start gap-3">
          <input
            type="checkbox"
            className="mt-0.5 h-4 w-4 accent-[var(--color-accent)]"
            checked={collect}
            onChange={(e) => setCollect(e.target.checked)}
          />
          <span>
            <span className="text-sm font-medium">{m.collect}</span>
            <span className="mt-0.5 block text-xs text-subtle">
              {m.collectHelp}
            </span>
          </span>
        </label>
        {collect && (
          <div className="flex flex-col gap-3 pl-7">
            <div className="sm:max-w-[12rem]">
              <Label htmlFor="ni-collect-due">{m.dueDate}</Label>
              <Input
                id="ni-collect-due"
                type="date"
                className="mt-2"
                value={dueDate}
                onChange={(e) => setDueDate(e.target.value)}
              />
            </div>
            <label
              className={cn(
                "flex items-start gap-3",
                email.trim() ? "cursor-pointer" : "opacity-60",
              )}
            >
              <input
                type="checkbox"
                className="mt-0.5 h-4 w-4 accent-[var(--color-accent)]"
                disabled={!email.trim()}
                checked={autoRemind && Boolean(email.trim())}
                onChange={(e) => setAutoRemind(e.target.checked)}
              />
              <span className="text-[13px]">
                {m.autoRemind}
                {!email.trim() && (
                  <span className="mt-0.5 block text-xs text-subtle">
                    {m.autoRemindNeedsEmail}
                  </span>
                )}
              </span>
            </label>
          </div>
        )}
      </Card>

      {outcome?.kind === "rejected" && (
        <div
          className="rounded-md border border-critical/40 bg-critical/10 px-4 py-3 text-[13px]"
          role="alert"
        >
          <p className="flex items-center gap-2 font-medium text-critical">
            <XCircle className="h-4 w-4" aria-hidden />
            {m.rejected}
          </p>
          <p className="mt-1 text-foreground">{outcome.message}</p>
          {outcome.reasons.length > 0 && (
            <ul className="mt-1 list-disc pl-5 text-muted">
              {outcome.reasons.map((reason) => (
                <li key={reason}>{reason}</li>
              ))}
            </ul>
          )}
          {outcome.inactive && (
            <p className="mt-2 text-foreground">{m.inactiveHint}</p>
          )}
        </div>
      )}
      {error && (
        <p className="text-[13px] text-critical" role="alert">
          {error}
        </p>
      )}

      <div className="flex items-center justify-end gap-3">
        <Link
          href="/dashboard/invoices"
          className="text-sm text-muted hover:text-foreground"
        >
          {t.common.cancel}
        </Link>
        <Button type="submit" disabled={sending}>
          {sending && <Loader2 className="h-4 w-4 animate-spin" aria-hidden />}
          {sending
            ? m.submitting
            : `${m.submit} · ${money(totals.total, locale)}`}
        </Button>
      </div>
    </form>
  );
}
