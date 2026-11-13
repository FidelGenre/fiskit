import Link from "next/link";
import { ArrowRight, BookOpen, CheckCircle2, XCircle } from "lucide-react";
import { getMessages } from "@/lib/i18n/server";
import { CodeTabs } from "@/components/marketing/code-tabs";
import { SOAP } from "@/components/marketing/sections";
import { CompareSlider } from "@/components/marketing/compare-slider";
import { SDK_LANGUAGES, SDK_SAMPLES } from "@/components/marketing/developers";
import { SAMPLE_BODIES, createInvoiceSamples } from "@/lib/code-samples";
import { InvoiceBuild, HubIcon, MobileFlow, SourceCluster } from "@/components/marketing/flow-diagram";
import { BeamCanvas } from "@/components/marketing/beam-canvas";


export async function Hero() {
  const { t } = await getMessages();
  const h = t.marketing.hero;
  return (
    <section className="relative overflow-hidden">
      {/* One light, born behind FisKit and opening towards both sides, with a faint grid in it */}
      <div className="pointer-events-none absolute inset-0 -z-10" aria-hidden>
        <div className="absolute inset-0 bg-[radial-gradient(ellipse_60%_65%_at_50%_42%,rgb(57_135_229/0.22),rgb(79_70_229/0.09)_45%,transparent_75%)]" />
        <div className="bg-grid absolute inset-0 [mask-image:radial-gradient(ellipse_50%_55%_at_50%_45%,black,transparent)]" />
      </div>

      {/* The scene: where you sell on the left, FisKit over the text, ARCA on the right; comets join them */}
      <div className="relative isolate flex flex-col px-4 pb-10 pt-8 sm:px-6 sm:py-14 lg:min-h-[calc(100svh-4rem)] lg:justify-center lg:px-0 lg:py-10">
        <BeamCanvas />
        <div className="grid items-center gap-8 lg:grid-cols-[minmax(0,1fr)_minmax(0,500px)_minmax(0,1fr)] xl:grid-cols-[minmax(0,1fr)_minmax(0,640px)_minmax(0,1fr)] lg:gap-4">
          <SourceCluster labels={h.flow} className="ml-auto hidden w-full max-w-[640px] lg:block" />
          <div>
            <div className="hidden lg:block">
              <HubIcon label={h.flow.hub} />
            </div>
            <div className="animate-enter mx-auto max-w-3xl text-center lg:mt-14">
              <p className="font-mono text-xs uppercase tracking-[0.22em] text-accent">{h.eyebrow}</p>
              <h1 className="mt-3 text-balance text-[34px] font-semibold leading-[1.05] tracking-tight sm:mt-4 sm:text-6xl lg:text-[46px] xl:text-[54px]">
                {h.titleStart}
                <span className="block bg-gradient-to-r from-[#9ec5f4] to-accent bg-clip-text text-transparent">
                  {h.titleHighlight}
                </span>
              </h1>
              <p className="mx-auto mt-4 max-w-lg text-pretty text-[15px] font-medium text-foreground/85 sm:mt-5 sm:text-lg">
                {h.subtitle}
              </p>
              <div className="mt-6 flex flex-wrap items-center justify-center gap-2.5 sm:mt-8 sm:gap-3">
                <Link
                  href="/signup"
                  className="group inline-flex h-11 items-center gap-2 rounded-md bg-foreground px-3.5 text-[13.5px] min-[390px]:px-4 min-[390px]:text-sm sm:px-5 font-medium text-background shadow-[0_0_0_1px_rgb(255_255_255/0.1),0_8px_30px_rgb(57_135_229/0.25)] transition-all hover:bg-foreground/90 active:scale-[0.98]"
                >
                  {h.start}
                  <ArrowRight className="h-4 w-4 transition-transform group-hover:translate-x-0.5" aria-hidden />
                </Link>
                <Link
                  href="/developers"
                  className="inline-flex h-11 items-center gap-2 rounded-md border border-border bg-surface/60 px-3.5 text-[13.5px] min-[390px]:px-4 min-[390px]:text-sm sm:px-5 font-medium text-foreground backdrop-blur transition-colors hover:border-border-strong hover:bg-surface"
                >
                  <BookOpen className="h-4 w-4 text-muted" aria-hidden />
                  {h.reference}
                </Link>
              </div>
            </div>

          </div>
          <InvoiceBuild labels={h.flow} className="hidden lg:block" />
        </div>
        <MobileFlow labels={h.flow} className="mt-10 lg:hidden" />
      </div>
    </section>
  );
}

/** The FisKit side of the slider: the same invoice as the SOAP envelope, in one call. */
const FISKIT_CALL = `POST /v1/invoices
Authorization: Bearer sk_live_••••
Idempotency-Key: sale-8812

{
  "voucher_type": "invoice_b",
  "receiver": { "document_type": "dni", "document_number": 30111222 },
  "amounts": { "total": 12100, "vat_rate": "21" }
}

→ 200 OK  { "number": 1842, "cae": "76451234567890" }`;

/**
 * The same thing seen from code: one call in your language (curl or an SDK), the CAE in the answer, and the
 * ARCA chores that are no longer yours.
 */
export async function HeroCode() {
  const { t } = await getMessages();
  const h = t.marketing.hero;
  const samples = { curl: createInvoiceSamples(SAMPLE_BODIES.invoiceC, "order-8812").curl, ...SDK_SAMPLES };
  return (
    <section aria-label={h.response} className="mx-auto max-w-5xl px-4 pb-8 sm:px-6">
      <div className="grid gap-4 lg:grid-cols-[1.35fr_1fr]">
        <div className="min-w-0">
          <CodeTabs samples={samples} languages={["curl", ...SDK_LANGUAGES]} title="POST /v1/invoices" className="h-full" />
        </div>
        <div className="min-w-0 overflow-hidden rounded-lg border border-border bg-surface">
          <div className="flex items-center justify-between border-b border-border px-4 py-2.5">
            <span className="font-mono text-xs text-subtle">{h.response}</span>
            <span className="inline-flex items-center gap-1.5 rounded-full border border-good/30 px-2 py-0.5 font-mono text-[11px] text-foreground">
              <span className="h-1.5 w-1.5 rounded-full bg-good" aria-hidden />
              200 OK · 812 ms
            </span>
          </div>
          <pre className="overflow-x-auto p-5 font-mono text-[12.5px] leading-relaxed text-foreground/85">
            <code>{`{
  "id": "6f1c2a90-…",
  "status": "authorized",
  "voucher_type": "invoice_c",
  "point_of_sale": 3,
  "number": 1842,
  "cae": "76451234567890",
  "cae_due_date": "2026-11-17"
}`}</code>
          </pre>
          <ul className="space-y-2 border-t border-border px-5 py-4 text-[13px] text-muted">
            {h.points.map((text) => (
              <li key={text} className="flex items-center gap-2">
                <CheckCircle2 className="h-3.5 w-3.5 shrink-0 text-good" aria-hidden />
                {text}
              </li>
            ))}
          </ul>
        </div>
      </div>
      <div className="mt-4 rounded-lg border border-border bg-background/60 px-5 py-4">
        <p className="text-sm font-medium">{h.skip.title}</p>
        <ul className="mt-3 grid gap-2 text-[13px] text-muted sm:grid-cols-2">
          {h.skip.items.map((text) => (
            <li key={text} className="flex items-center gap-2">
              <XCircle className="h-3.5 w-3.5 shrink-0 text-subtle" aria-hidden />
              <span className="line-through decoration-subtle/60">{text}</span>
            </li>
          ))}
        </ul>
        <div className="mt-4">
          <CompareSlider
            before={SOAP}
            after={FISKIT_CALL}
            beforeLabel={h.skip.before}
            afterLabel={h.skip.after}
            label={h.skip.slider}
          />
        </div>
      </div>
    </section>
  );
}
