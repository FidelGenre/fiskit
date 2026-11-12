import Link from "next/link";
import {
  ArrowRight,
  Calculator,
  Cloud,
  Code2,
  Check,
  FileKey2,
  FlaskConical,
  KeyRound,
  Layers,
  LockKeyhole,
  RefreshCcw,
  Repeat,
  Webhook,
  ShieldCheck,
  Zap,
} from "lucide-react";
import type { ReactNode } from "react";
import { siClaude, siDotnet, siGo, siMercadopago, siNodedotjs, siOpenjdk, siPhp, siPython, siWoocommerce, siWordpress } from "simple-icons";
import { BrandIcon } from "@/components/marketing/brand-icon";
import { cn } from "@/lib/utils";
import { PRODUCT_NAME } from "@/lib/brand";
import { getMessages } from "@/lib/i18n/server";
import { PLAN_CODES, PLANS, approximateUsd, formatCount, formatPesos } from "@/lib/plans";
import { CONTACT_EMAIL } from "@/lib/public-api";

function Header({ label, title, description }: { label: string; title: string; description: string }) {
  return (
    <div className="mx-auto max-w-2xl text-center">
      <p className="font-mono text-xs uppercase tracking-[0.18em] text-accent">{label}</p>
      <h2 className="mt-3 text-balance text-3xl font-semibold tracking-tight sm:text-4xl">{title}</h2>
      <p className="mt-4 text-pretty text-muted">{description}</p>
    </div>
  );
}

/* ---------------------------------------------------------------- Before and after */

const SOAP = `<soap:Envelope xmlns:soap="…" xmlns:ar="http://ar.gov.afip.dif.FEV1/">
  <soap:Body>
    <ar:FECAESolicitar>
      <ar:Auth>
        <ar:Token>PD94bWwgdmVyc2lvbj0iMS4wIi…</ar:Token>
        <ar:Sign>dGhpcyBpcyBhIENNUyBzaWduYX…</ar:Sign>
        <ar:Cuit>20123456789</ar:Cuit>
      </ar:Auth>
      <ar:FeCAEReq>
        <ar:FeCabReq>
          <ar:CantReg>1</ar:CantReg><ar:PtoVta>3</ar:PtoVta><ar:CbteTipo>6</ar:CbteTipo>
        </ar:FeCabReq>
        <ar:FeDetReq><ar:FECAEDetRequest>
          <ar:Concepto>1</ar:Concepto><ar:DocTipo>96</ar:DocTipo>
          <ar:CbteDesde>1842</ar:CbteDesde><ar:CbteHasta>1842</ar:CbteHasta>
          <ar:CondicionIVAReceptorId>5</ar:CondicionIVAReceptorId>
          …
        </ar:FECAEDetRequest></ar:FeDetReq>
      </ar:FeCAEReq>
    </ar:FECAESolicitar>
  </soap:Body>
</soap:Envelope>`;

export async function Comparison() {
  const { t } = await getMessages();
  const c = t.marketing.comparison;
  return (
    <section className="mx-auto max-w-6xl px-4 py-24 sm:px-6">
      <Header
        label={c.label}
        title={c.title}
        description={c.description}
      />
      <div className="mt-12 grid gap-4 lg:grid-cols-2">
        <div className="min-w-0 rounded-xl border border-border bg-surface/60">
          <div className="flex items-center justify-between border-b border-border px-4 py-3">
            <span className="text-[13px] text-muted">{c.direct}</span>
            <span className="font-mono text-[11px] text-subtle">SOAP 1.1 · XML · CMS</span>
          </div>
          <pre className="max-h-[360px] overflow-auto p-4 font-mono text-[11.5px] leading-relaxed text-subtle">
            <code>{SOAP}</code>
          </pre>
        </div>
        <div className="flex min-w-0 flex-col rounded-xl border border-accent/30 bg-surface shadow-[0_0_60px_-20px_rgb(57_135_229/0.35)]">
          <div className="flex items-center justify-between border-b border-border px-4 py-3">
            <span className="text-[13px] text-foreground">{c.withProduct(PRODUCT_NAME)}</span>
            <span className="font-mono text-[11px] text-subtle">REST · JSON</span>
          </div>
          <pre className="flex-1 overflow-auto p-4 font-mono text-[12.5px] leading-relaxed text-foreground/85">
            <code>{`POST /v1/invoices
{
  "voucher_type": "invoice_b",
  "receiver": {
    "document_type": "dni",
    "document_number": 30111222
  },
  "amounts": {
    "total": 12100,
    "vat_rate": "21"
  }
}`}</code>
          </pre>
          <p className="mt-auto border-t border-border px-4 py-3 text-[13px] text-muted">
            {c.footer}
          </p>
        </div>
      </div>
    </section>
  );
}

/* ---------------------------------------------------------------- Product */

export async function Features() {
  const { t } = await getMessages();
  const f = t.marketing.features;
  const items: { icon: typeof Zap; title: string; text: string; classes?: string }[] = [
    { icon: Repeat, ...f.items.idempotency },
    { icon: RefreshCcw, ...f.items.reconciliation },
    { icon: Calculator, ...f.items.vat },
    { icon: Layers, ...f.items.numbering },
    { icon: FlaskConical, ...f.items.environments },
    { icon: FileKey2, ...f.items.errors },
    { icon: Zap, ...f.items.tickets },
    { icon: LockKeyhole, ...f.items.encryption },
    { icon: ShieldCheck, ...f.items.isolation },
  ];
  return (
    <section id="product" className="mx-auto max-w-6xl scroll-mt-20 px-4 py-24 sm:px-6">
      <Header
        label={f.label}
        title={f.title}
        description={f.description}
      />
      <div className="mt-12 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {items.map(({ icon: Icon, title, text, classes }) => (
          <div
            key={title}
            className={cn(
              "group relative overflow-hidden rounded-xl border border-border bg-surface p-6 transition-colors hover:border-border-strong",
              classes,
            )}
          >
            <div className="pointer-events-none absolute -right-10 -top-10 h-32 w-32 rounded-full bg-accent/0 blur-2xl transition-colors duration-500 group-hover:bg-accent/15" aria-hidden />
            <div className="grid h-9 w-9 place-items-center rounded-lg border border-border bg-surface-raised">
              <Icon className="h-4 w-4 text-foreground" aria-hidden />
            </div>
            <h3 className="mt-5 text-[15px] font-medium">{title}</h3>
            <p className="mt-2 text-sm leading-relaxed text-muted">{text}</p>
          </div>
        ))}
      </div>
    </section>
  );
}

/* ---------------------------------------------------------------- How it works */

/* ---------------------------------------------------------------- Mercado Pago without code */

/** Everything FisKit plugs into, as a moving strip right under the hero. */
const WORKS_WITH: { name: string; icon: ReactNode }[] = [
  { name: "Tiendanube", icon: <Cloud className="h-[55%] w-[55%] text-[#6f8cff]" aria-hidden /> },
  { name: "WooCommerce", icon: <BrandIcon icon={siWoocommerce} className="h-[90%] w-[90%]" /> },
  { name: "Mercado Pago", icon: <BrandIcon icon={siMercadopago} className="h-[60%] w-[60%]" /> },
  { name: "WordPress", icon: <BrandIcon icon={siWordpress} className="h-[55%] w-[55%]" /> },
  { name: "Node.js", icon: <BrandIcon icon={siNodedotjs} className="h-[55%] w-[55%]" /> },
  { name: "Python", icon: <BrandIcon icon={siPython} className="h-[55%] w-[55%]" /> },
  { name: "PHP", icon: <BrandIcon icon={siPhp} className="h-[60%] w-[60%]" /> },
  { name: "Java", icon: <BrandIcon icon={siOpenjdk} className="h-[55%] w-[55%]" /> },
  { name: ".NET", icon: <BrandIcon icon={siDotnet} className="h-[60%] w-[60%]" /> },
  { name: "Go", icon: <BrandIcon icon={siGo} className="h-[65%] w-[65%]" /> },
  { name: "MCP", icon: <BrandIcon icon={siClaude} className="h-[55%] w-[55%]" /> },
  { name: "API REST", icon: <Code2 className="h-[50%] w-[50%] text-[#8fbaf0]" aria-hidden /> },
  { name: "Webhooks", icon: <Webhook className="h-[50%] w-[50%] text-foreground" aria-hidden /> },
];

export async function WorksWith() {
  const { t } = await getMessages();
  const pills = (copy: boolean) =>
    WORKS_WITH.map((item) => (
      <li
        key={(copy ? "copy-" : "") + item.name}
        className={cn(
          "mx-1.5 my-1.5 flex shrink-0 items-center gap-2.5 rounded-full border border-border bg-surface py-1.5 pl-1.5 pr-4 text-sm text-muted",
          copy && "marquee-copy",
        )}
        aria-hidden={copy || undefined}
      >
        <span className="grid h-7 w-7 place-items-center rounded-full bg-[#141414]">{item.icon}</span>
        {item.name}
      </li>
    ));
  return (
    <section aria-label={t.marketing.integrations.worksWith} className="mx-auto max-w-6xl px-4 pb-4 pt-2 sm:px-6">
      <p className="text-center font-mono text-xs uppercase tracking-[0.18em] text-subtle">
        {t.marketing.integrations.worksWith}
      </p>
      <div className="marquee mt-5">
        <ul className="marquee-track">
          {pills(false)}
          {pills(true)}
        </ul>
      </div>
    </section>
  );
}

const WOOCOMMERCE_DOWNLOAD ="https://github.com/fiskitapp/fiskit-woocommerce/releases/latest";

/** Where companies that sell without programming plug FisKit in, and the developer route next to them. */
export async function Integrations() {
  const { t } = await getMessages();
  const m = t.marketing.integrations;
  const items: { key: keyof typeof m.items; badge: ReactNode; href: string; external?: boolean; ready: boolean }[] = [
    {
      key: "tiendanube",
      badge: <span className="grid h-10 w-10 place-items-center rounded-lg border border-border bg-[#141414]"><Cloud className="h-5 w-5 text-[#6f8cff]" aria-hidden /></span>,
      href: "/dashboard/integrations",
      ready: false,
    },
    {
      key: "woocommerce",
      badge: <span className="grid h-10 w-10 place-items-center rounded-lg border border-border bg-[#141414]"><BrandIcon icon={siWoocommerce} className="h-9 w-9" /></span>,
      href: WOOCOMMERCE_DOWNLOAD,
      external: true,
      ready: true,
    },
    {
      key: "mercadopago",
      badge: <span className="grid h-10 w-10 place-items-center rounded-lg border border-border bg-[#141414]"><BrandIcon icon={siMercadopago} className="h-6 w-6" /></span>,
      href: "/dashboard/integrations",
      ready: true,
    },
    {
      key: "developers",
      badge: (
        <span className="grid h-10 w-10 place-items-center rounded-lg border border-border bg-surface-raised">
          <KeyRound className="h-4 w-4 text-foreground" aria-hidden />
        </span>
      ),
      href: "/developers",
      ready: true,
    },
  ];
  return (
    <section id="integrations" className="mx-auto max-w-6xl scroll-mt-20 px-4 py-24 sm:px-6">
      <Header label={m.label} title={m.title} description={m.description} />
      <div className="mt-12 grid gap-4 sm:grid-cols-2">
        {items.map(({ key, badge, href, external, ready }) => {
          const item = m.items[key];
          const linkClass =
            "group mt-5 inline-flex items-center gap-1.5 text-sm font-medium text-foreground underline-offset-4 hover:underline";
          const content = (
            <>
              {item.cta}
              <ArrowRight className="h-4 w-4 transition-transform group-hover:translate-x-0.5" aria-hidden />
            </>
          );
          return (
            <div key={key} className="flex flex-col rounded-xl border border-border bg-surface p-6 transition-colors hover:border-border-strong">
              <div className="flex items-center justify-between gap-3">
                {badge}
                <span
                  className={cn(
                    "rounded-full border px-2.5 py-0.5 text-xs",
                    ready ? "border-good/40 text-good" : "border-border text-muted",
                  )}
                >
                  {ready ? m.available : m.soon}
                </span>
              </div>
              <h3 className="mt-5 text-[15px] font-medium">{item.name}</h3>
              <p className="mt-2 flex-1 text-sm leading-relaxed text-muted">{item.text}</p>
              {external ? (
                <a href={href} target="_blank" rel="noopener noreferrer" className={linkClass}>
                  {content}
                </a>
              ) : (
                <Link href={href} className={linkClass}>
                  {content}
                </Link>
              )}
            </div>
          );
        })}
      </div>
    </section>
  );
}

export async function MercadoPago() {
  const { t } = await getMessages();
  const m = t.marketing.mercadopago;
  return (
    <section id="mercadopago" className="scroll-mt-20 overflow-x-clip">
      <div className="mx-auto grid max-w-6xl grid-cols-[minmax(0,1fr)] items-center gap-12 px-4 py-24 sm:px-6 lg:grid-cols-[minmax(0,1.05fr)_minmax(0,1fr)]">
        <div>
          <p className="font-mono text-xs uppercase tracking-[0.18em] text-accent">{m.label}</p>
          <h2 className="mt-3 text-balance text-3xl font-semibold tracking-tight sm:text-4xl">{m.title}</h2>
          <p className="mt-4 text-pretty text-muted">{m.description}</p>
          <ol className="mt-8 flex flex-col gap-5">
            {m.steps.map((step, i) => (
              <li key={step.title} className="flex gap-4">
                <span className="grid h-7 w-7 shrink-0 place-items-center rounded-full border border-border bg-surface font-mono text-xs text-muted">
                  {i + 1}
                </span>
                <div>
                  <p className="font-medium">{step.title}</p>
                  <p className="mt-1 text-sm leading-relaxed text-muted">{step.text}</p>
                </div>
              </li>
            ))}
          </ol>
          <ul className="mt-8 flex flex-col gap-2 text-sm text-muted">
            {m.extras.map((extra) => (
              <li key={extra} className="flex items-center gap-2">
                <Check className="h-4 w-4 shrink-0 text-good" aria-hidden />
                {extra}
              </li>
            ))}
          </ul>
          <Link
            href="/signup"
            className="group mt-8 inline-flex h-11 items-center gap-2 rounded-md bg-foreground px-5 text-sm font-medium text-background transition-all hover:bg-foreground/90 active:scale-[0.98]"
          >
            {m.cta}
            <ArrowRight className="h-4 w-4 transition-transform group-hover:translate-x-0.5" aria-hidden />
          </Link>
        </div>

        {/* What happens, as the company sees it: a payment comes in and the invoice goes out */}
        <div className="relative" aria-hidden>
          <div className="pointer-events-none absolute -inset-6 -z-10 rounded-3xl bg-[radial-gradient(closest-side,rgb(0_177_234/0.18),transparent)] blur-2xl" />
          <ol className="flex flex-col gap-3">
            <DemoStep
              badge={<span className="grid h-9 w-9 place-items-center rounded-lg border border-border bg-[#141414]"><BrandIcon icon={siMercadopago} className="h-5 w-5" /></span>}
              title={m.demo.paid}
              detail={m.demo.paidDetail}
              value="$ 12.500,00"
              time="14:02:07"
            />
            <DemoStep
              badge={<span className="grid h-9 w-9 place-items-center rounded-lg bg-foreground text-[11px] font-bold text-background">C</span>}
              title={m.demo.invoiced}
              detail="Factura C 0001-00000128 · CAE 76451234567890"
              value={m.demo.seconds(4)}
              time="14:02:11"
              highlight
            />
            <DemoStep
              badge={<span className="grid h-9 w-9 place-items-center rounded-lg border border-border bg-surface text-muted">@</span>}
              title={m.demo.emailed}
              detail={m.demo.emailedDetail}
              value="PDF"
              time="14:02:13"
            />
          </ol>
        </div>
      </div>
    </section>
  );
}

function DemoStep({ badge, title, detail, value, time, highlight = false }: {
  badge: ReactNode;
  title: string;
  detail: string;
  value: string;
  time: string;
  highlight?: boolean;
}) {
  return (
    <li
      className={cn(
        "flex items-center gap-4 rounded-xl border bg-surface/90 p-4 shadow-[0_20px_50px_-20px_rgb(0_0_0/0.8)] backdrop-blur",
        highlight ? "border-good/40" : "border-border",
      )}
    >
      {badge}
      <div className="min-w-0 flex-1">
        <p className="flex items-center gap-2 text-sm font-medium">
          {highlight && <span className="h-1.5 w-1.5 rounded-full bg-good" />}
          {title}
        </p>
        <p className="mt-0.5 truncate font-mono text-xs text-muted">{detail}</p>
      </div>
      <div className="shrink-0 text-right">
        <p className="font-mono text-sm tabular-nums">{value}</p>
        <p className="mt-0.5 font-mono text-[11px] text-subtle">{time}</p>
      </div>
    </li>
  );
}

export async function HowItWorks() {
  const { t } = await getMessages();
  const h = t.marketing.howItWorks;
  const steps: { icon: typeof Zap; title: string; text: string; detail: ReactNode }[] = [
    { icon: FileKey2, ...h.steps.upload, detail: <span className="font-mono">{h.steps.upload.detail}</span> },
    { icon: KeyRound, ...h.steps.key, detail: <span className="font-mono">sk_test_4Fq9••••••••</span> },
    { icon: Zap, ...h.steps.issue, detail: <span className="font-mono">status: &quot;authorized&quot;</span> },
  ];
  return (
    <section id="how-it-works" className="scroll-mt-20 border-y border-border bg-surface/40">
      <div className="mx-auto max-w-6xl px-4 py-24 sm:px-6">
        <Header
          label={h.label}
          title={h.title}
          description={h.description}
        />
        <ol className="mt-12 grid gap-4 md:grid-cols-3">
          {steps.map(({ icon: Icon, title, text, detail }, i) => (
            <li key={title} className="relative rounded-xl border border-border bg-background p-6">
              <div className="flex items-center justify-between">
                <span className="font-mono text-xs text-subtle">0{i + 1}</span>
                <Icon className="h-4 w-4 text-muted" aria-hidden />
              </div>
              <h3 className="mt-6 text-lg font-medium">{title}</h3>
              <p className="mt-2 text-sm leading-relaxed text-muted">{text}</p>
              <div className="mt-5 rounded-md border border-border bg-surface px-3 py-2 text-xs text-muted">{detail}</div>
            </li>
          ))}
        </ol>
      </div>
    </section>
  );
}

/* ---------------------------------------------------------------- Pricing */

export async function Pricing() {
  const { locale, t } = await getMessages();
  const p = t.marketing.pricing;
  const plans = PLAN_CODES.map((code) => {
    const plan = PLANS[code];
    const texts = p.plans[code];
    const price = plan.price === null ? p.plans.enterprise.price : formatPesos(plan.price, locale);
    const limits: string[] = [];
    if (plan.quota !== null) limits.push(p.invoicesPerMonth(formatCount(plan.quota, locale)));
    if (plan.extraInvoice !== null) limits.push(p.extraInvoice(formatPesos(plan.extraInvoice, locale)));
    else if (plan.quota !== null) limits.push(p.stopsAtLimit);
    return {
      code,
      ...texts,
      price,
      paid: plan.price !== null && plan.price > 0,
      usd: plan.price !== null && plan.price > 0 ? approximateUsd(plan.price) : null,
      includes: [...limits, ...texts.includes],
      href: code === "enterprise" ? `mailto:${CONTACT_EMAIL}` : "/signup",
      highlighted: code === "starter",
    };
  });
  return (
    <section id="pricing" className="mx-auto max-w-6xl scroll-mt-20 px-4 py-24 sm:px-6">
      <Header label={p.label} title={p.title} description={p.description} />
      <div className="mt-12 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        {plans.map((plan) => (
          <div
            key={plan.code}
            className={cn(
              "relative flex flex-col rounded-xl border p-6",
              plan.highlighted
                ? "border-accent/40 bg-surface shadow-[0_0_80px_-30px_rgb(57_135_229/0.5)]"
                : "border-border bg-surface/60",
            )}
          >
            {plan.highlighted && (
              <span className="absolute -top-3 left-6 rounded-full border border-accent/40 bg-background px-2.5 py-0.5 text-[11px] font-medium text-foreground">
                {p.recommended}
              </span>
            )}
            <h3 className="text-sm font-medium text-muted">{plan.name}</h3>
            <p className="mt-3 text-3xl font-semibold tracking-tight">
              {plan.price}
              {plan.paid && <span className="ml-1 text-sm font-normal text-subtle">ARS {p.perMonth}</span>}
            </p>
            {plan.usd && <p className="mt-0.5 text-xs text-subtle">{plan.usd}</p>}
            <p className="mt-1 text-sm text-subtle">{plan.detail}</p>
            <ul className="mb-8 mt-6 space-y-2.5 text-sm">
              {plan.includes.map((item) => (
                <li key={item} className="flex items-start gap-2.5">
                  <Check className="mt-0.5 h-4 w-4 shrink-0 text-good" aria-hidden />
                  <span className="text-muted">{item}</span>
                </li>
              ))}
            </ul>
            <Link
              href={plan.href}
              className={cn(
                "mt-auto inline-flex h-10 items-center justify-center rounded-md text-sm font-medium transition-all active:scale-[0.98]",
                plan.highlighted
                  ? "bg-foreground text-background hover:bg-foreground/90"
                  : "border border-border text-foreground hover:border-border-strong hover:bg-surface-raised",
              )}
            >
              {plan.cta}
            </Link>
          </div>
        ))}
      </div>
      <p className="mx-auto mt-8 max-w-3xl text-center text-xs leading-relaxed text-subtle">{p.footnote}</p>
    </section>
  );
}

/* ---------------------------------------------------------------- FAQ */

export async function Faq() {
  const { t } = await getMessages();
  const q = t.marketing.faq;
  return (
    <section id="faq" className="mx-auto max-w-3xl scroll-mt-20 px-4 py-24 sm:px-6">
      <Header label={q.label} title={q.title} description={q.description} />
      <div className="mt-12 divide-y divide-border rounded-xl border border-border bg-surface/60">
        {q.items.map(({ question, answer }) => (
          <details key={question} className="group px-5 [&_summary::-webkit-details-marker]:hidden">
            <summary className="flex cursor-pointer list-none items-center justify-between gap-4 py-4 text-[15px] font-medium">
              {question}
              <span className="grid h-6 w-6 shrink-0 place-items-center rounded-full border border-border text-muted transition-transform group-open:rotate-45" aria-hidden>
                +
              </span>
            </summary>
            <p className="pb-5 text-sm leading-relaxed text-muted">{answer}</p>
          </details>
        ))}
      </div>
    </section>
  );
}

/* ---------------------------------------------------------------- Closing */

export async function FinalCta() {
  const { t } = await getMessages();
  const f = t.marketing.finalCta;
  return (
    <section className="mx-auto max-w-6xl px-4 pb-24 sm:px-6">
      <div className="relative overflow-hidden rounded-2xl border border-border bg-surface px-6 py-16 text-center">
        <div className="pointer-events-none absolute inset-0 bg-[radial-gradient(ellipse_at_bottom,rgb(57_135_229/0.22),transparent_60%)]" aria-hidden />
        <h2 className="relative text-balance text-3xl font-semibold tracking-tight sm:text-4xl">
          {f.title}
        </h2>
        <p className="relative mx-auto mt-4 max-w-xl text-muted">
          {f.text}
        </p>
        <Link
          href="/signup"
          className="group relative mt-8 inline-flex h-11 items-center gap-2 rounded-md bg-foreground px-5 text-sm font-medium text-background transition-all hover:bg-foreground/90 active:scale-[0.98]"
        >
          {f.start}
          <ArrowRight className="h-4 w-4 transition-transform group-hover:translate-x-0.5" aria-hidden />
        </Link>
      </div>
    </section>
  );
}
