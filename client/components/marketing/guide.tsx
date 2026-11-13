import { cn } from "@/lib/utils";
import Image, { type StaticImageData } from "next/image";
import { ZoomableShot } from "@/components/marketing/zoomable-shot";
import Link from "next/link";
import { ArrowUpRight, Check } from "lucide-react";
import type { ReactNode } from "react";
import { CopyButton } from "@/components/dashboard/copy-button";
import { PRODUCT_NAME } from "@/lib/brand";
import { CodeTabs } from "@/components/marketing/code-tabs";
import { createInvoiceSamples, SAMPLE_BODIES } from "@/lib/code-samples";
import { API_DOCS_URL, CONTACT_EMAIL } from "@/lib/public-api";
import { getMessages } from "@/lib/i18n/server";
import type { Messages } from "@/lib/i18n/messages";
import { GuideChooser } from "@/components/marketing/guide-chooser";
import fiskitRequestImage from "@/public/guide/fiskit-1-pedido.png";
import fiskitCopyImage from "@/public/guide/fiskit-2-pedido-listo.png";
import fiskitPasteImage from "@/public/guide/fiskit-3-pegar.png";
import fiskitTestImage from "@/public/guide/fiskit-4-prueba.png";
import loginImage from "@/public/guide/arca-0-login.png";
import homeImage from "@/public/guide/arca-0-inicio.png";
import searchRelationsImage from "@/public/guide/arca-0-buscar-relaciones.png";
import adhereImage from "@/public/guide/arca-0-adherir.png";
import categoriesImage from "@/public/guide/arca-1b-categorias.png";
import searchWsassImage from "@/public/guide/arca-4-buscar-wsass.png";
import organismsImage from "@/public/guide/arca-1-organismos.png";
import wsassImage from "@/public/guide/arca-2-wsass.png";
import confirmImage from "@/public/guide/arca-3-confirmar.png";
import menuImage from "@/public/guide/wsass-1-menu.png";
import newCertificateImage from "@/public/guide/wsass-2-nuevo.png";
import resultImage from "@/public/guide/wsass-3-resultado.png";
import authorizationImage from "@/public/guide/wsass-4-autorizacion.png";
import certSearchImage from "@/public/guide/cert-1-buscar.png";
import certListImage from "@/public/guide/cert-2-lista.png";
import certAddImage from "@/public/guide/cert-3-agregar.png";
import certCreatedImage from "@/public/guide/cert-4-creado.png";
import certDownloadImage from "@/public/guide/cert-5-descargar.png";
import relationComputerImage from "@/public/guide/rel-5-computador.png";
import relationConfirmImage from "@/public/guide/rel-5b-confirmar.png";
import relationConfirmedImage from "@/public/guide/rel-6-confirmado.png";
import relationNewImage from "@/public/guide/rel-1-nueva.png";
import relationArcaImage from "@/public/guide/rel-2-arca.png";
import relationServiceImage from "@/public/guide/rel-3-wsfe.png";
import relationRepresentativeImage from "@/public/guide/rel-4-representante.png";
import posCompanyImage from "@/public/guide/pv-1-empresa.png";
import posMenuImage from "@/public/guide/pv-2-menu.png";
import posAddImage from "@/public/guide/pv-3-agregar.png";
import posSystemImage from "@/public/guide/pv-4-sistema.png";

/** ARCA pages. WSASS only opens after logging in to ARCA. */
export const ARCA_LOGIN_URL = "https://auth.afip.gob.ar/contribuyente_/login.xhtml";
const WSASS_URL = "https://wsass-homo.afip.gob.ar/wsass/portal/main.aspx";

const RESPONSE = `{
  "id": "20e0287c-eba4-4e17-803a-e60a4561298f",
  "status": "authorized",
  "point_of_sale": 1,
  "voucher_type": "invoice_c",
  "number": 1,
  "cae": "86451064578686",
  "cae_due_date": "2026-11-19"
}`;

/** Renders {text} in bold and replaces {product} with the brand. */
export function Rich({ text }: { text: string }) {
  return (
    <>
      {text.split(/\{([^}]+)\}/).map((part, i) =>
        i % 2 === 0 ? (
          part
        ) : part === "product" ? (
          PRODUCT_NAME
        ) : (
          <strong key={i} className="font-medium text-foreground">
            {part}
          </strong>
        ),
      )}
    </>
  );
}

function Code({ title, code }: { title: string; code: string }) {
  return (
    <div className="overflow-hidden rounded-lg border border-border bg-surface">
      <div className="flex items-center justify-between border-b border-border py-1 pl-4 pr-1">
        <span className="font-mono text-xs text-subtle">{title}</span>
        <CopyButton value={code} />
      </div>
      <pre className="overflow-x-auto p-4 font-mono text-[12.5px] leading-relaxed text-muted">
        <code>{code}</code>
      </pre>
    </div>
  );
}

export function ExternalLink({ href, children }: { href: string; children: ReactNode }) {
  return (
    <a
      href={href}
      target="_blank"
      rel="noreferrer"
      className="inline-flex items-center gap-1 text-sm font-medium text-accent hover:underline"
    >
      {children}
      <ArrowUpRight className="h-3.5 w-3.5" aria-hidden />
    </a>
  );
}

export function InternalLink({ href, children }: { href: string; children: ReactNode }) {
  return (
    <Link href={href} className="inline-flex items-center gap-1 text-sm font-medium text-accent hover:underline">
      {children} →
    </Link>
  );
}

export function Step({ number, word, title, children }: { number: number; word: string; title: string; children: ReactNode }) {
  return (
    <section className="relative grid gap-4 border-t border-border py-10 sm:grid-cols-[9rem_1fr]" aria-labelledby={`step-${number}`}>
      <p className="font-mono text-xs uppercase tracking-[0.18em] text-subtle">
        {word} {number}
      </p>
      <div className="min-w-0">
        <h2 id={`step-${number}`} className="text-xl font-semibold tracking-tight">
          {title}
        </h2>
        <div className="mt-3 flex flex-col gap-4 text-[15px] leading-relaxed text-muted">{children}</div>
      </div>
    </section>
  );
}

export type Shot = { src: StaticImageData; alt: string };

/**
 * ARCA screenshot (with sample data) with a red frame where to click.
 *
 * @param inGrid shown next to others: it takes its column's width instead of its own
 */
function Screenshot({ shot, inGrid = false }: { shot: Shot; inGrid?: boolean }) {
  return (
    // Images are exported at 2x; showing them at 75% of their real size keeps the same text size in all of them
    // A raised frame sets each screenshot apart from the page and from its neighbour
    <figure
      className={cn(
        "rounded-xl border border-border-strong bg-surface-raised p-1.5 shadow-[0_8px_30px_-12px_rgb(0_0_0/0.8)] transition-colors hover:border-foreground/40",
        inGrid ? "w-full" : "mt-3 w-fit max-w-full",
      )}
      style={inGrid ? undefined : { width: Math.min(720, Math.round(shot.src.width / 2) + 12) }}
    >
      <ZoomableShot src={shot.src.src} width={shot.src.width} height={shot.src.height} alt={shot.alt}>
        <Image
          src={shot.src}
          alt={shot.alt}
          sizes="(min-width: 1024px) 560px, (min-width: 640px) 50vw, 100vw"
          className="h-auto w-full rounded-lg bg-white"
          placeholder="blur"
        />
      </ZoomableShot>
    </figure>
  );
}

export function Numbered({ items, shots = {} }: { items: string[]; shots?: Record<number, Shot[]> }) {
  return (
    <ol className="flex flex-col gap-3">
      {items.map((item, i) => (
        <li key={i} className="flex gap-3">
          <span className="mt-0.5 grid h-6 w-6 shrink-0 place-items-center rounded-full border border-border bg-surface font-mono text-[11px] text-subtle">
            {String.fromCharCode(97 + i)}
          </span>
          <div className="min-w-0 flex-1">
            <div className="max-w-3xl">
              <Rich text={item} />
            </div>
            {shots[i] && shots[i].length > 1 ? (
              // Several screenshots of one step: two per row (one on phones), in reading order
              <div className="mt-4 grid grid-cols-1 items-start gap-4 sm:grid-cols-2">
                {shots[i].map((shot) => (
                  <Screenshot key={shot.alt} shot={shot} inGrid />
                ))}
              </div>
            ) : (
              shots[i]?.map((shot) => <Screenshot key={shot.alt} shot={shot} />)
            )}
          </div>
        </li>
      ))}
    </ol>
  );
}

/** ARCA screenshots for the three production steps: certificate, permission and point of sale. */
export function liveShots(images: Messages["guide"]["live"]["images"]): Shot[][] {
  return [
    [
      { src: certSearchImage, alt: images.certSearch },
      { src: certListImage, alt: images.certList },
      { src: certAddImage, alt: images.certAdd },
      { src: certCreatedImage, alt: images.certCreated },
      { src: certDownloadImage, alt: images.certDownload },
    ],
    [
      { src: relationNewImage, alt: images.relationNew },
      { src: relationArcaImage, alt: images.relationArca },
      { src: relationServiceImage, alt: images.relationService },
      { src: relationRepresentativeImage, alt: images.relationRepresentative },
      { src: relationComputerImage, alt: images.relationComputer },
      { src: relationConfirmImage, alt: images.relationConfirm },
      { src: relationConfirmedImage, alt: images.relationConfirmed },
    ],
    [
      { src: posCompanyImage, alt: images.posCompany },
      { src: posMenuImage, alt: images.posMenu },
      { src: posAddImage, alt: images.posAdd },
      { src: posSystemImage, alt: images.posSystem },
    ],
  ];
}

export { fiskitRequestImage, fiskitTestImage };

export async function Guide() {
  const { t } = await getMessages();
  const g = t.guide;
  return (
    <div className="mx-auto max-w-6xl px-4 pb-24 pt-16 sm:px-6 [&_p]:max-w-3xl">
      <header className="max-w-2xl">
        <p className="font-mono text-xs uppercase tracking-[0.18em] text-accent">{g.label}</p>
        <h1 className="mt-3 text-balance text-4xl font-semibold tracking-tight">{g.title}</h1>
        <p className="mt-4 text-pretty text-muted">{g.description}</p>
      </header>

      <GuideChooser current="api" />

      <div className="mt-10 rounded-xl border border-border bg-surface p-6">
        <h2 className="text-sm font-medium">{g.how.title}</h2>
        <ul className="mt-4 flex flex-col gap-3">
          {g.how.items.map((item, i) => (
            <li key={i} className="flex gap-3 text-[15px] leading-relaxed text-muted">
              <Check className="mt-1 h-4 w-4 shrink-0 text-good" aria-hidden />
              <span>
                <Rich text={item} />
              </span>
            </li>
          ))}
        </ul>
      </div>

      <div className="mt-12">
        <Step number={1} word={g.stepWord} title={g.account.title}>
          <p>{g.account.text}</p>
          <InternalLink href="/signup">{g.account.link}</InternalLink>
        </Step>

        <Step number={2} word={g.stepWord} title={g.arca.title}>
          <p>
            <Rich text={g.arca.text} />
          </p>
          <Numbered
            items={g.arca.steps}
            shots={{
              0: [
                { src: fiskitRequestImage, alt: g.arca.images.fiskitRequest },
                { src: fiskitCopyImage, alt: g.arca.images.fiskitCopy },
              ],
              1: [
                { src: loginImage, alt: g.arca.images.login },
                { src: homeImage, alt: g.arca.images.home },
              ],
              2: [
                { src: searchRelationsImage, alt: g.arca.images.searchRelations },
                { src: adhereImage, alt: g.arca.images.adhere },
                { src: organismsImage, alt: g.arca.images.organisms },
                { src: categoriesImage, alt: g.arca.images.categories },
                { src: wsassImage, alt: g.arca.images.wsass },
                { src: confirmImage, alt: g.arca.images.confirm },
              ],
              3: [
                { src: searchWsassImage, alt: g.arca.images.searchWsass },
                { src: menuImage, alt: g.arca.images.menu },
              ],
              4: [{ src: newCertificateImage, alt: g.arca.images.newCertificate }],
              5: [
                { src: resultImage, alt: g.arca.images.result },
                { src: fiskitPasteImage, alt: g.arca.images.fiskitPaste },
              ],
              6: [{ src: authorizationImage, alt: g.arca.images.authorization }],
              7: [{ src: fiskitTestImage, alt: g.arca.images.fiskitTest }],
            }}
          />
          <p className="text-xs text-subtle">{g.arca.sampleData}</p>
          <div className="flex flex-wrap gap-x-6 gap-y-2">
            <ExternalLink href={ARCA_LOGIN_URL}>{g.arca.arcaLink}</ExternalLink>
            <ExternalLink href={WSASS_URL}>{g.arca.wsassLink}</ExternalLink>
          </div>
        </Step>

        <Step number={3} word={g.stepWord} title={g.key.title}>
          <p>
            <Rich text={g.key.text} />
          </p>
          <InternalLink href="/dashboard/keys">{g.key.link}</InternalLink>
        </Step>

        <Step number={4} word={g.stepWord} title={g.invoice.title}>
          <p>
            <Rich text={g.invoice.text} />
          </p>
          <CodeTabs samples={createInvoiceSamples(SAMPLE_BODIES.invoiceC, "order-1001")} title={g.invoice.title} />
          <Code title={g.invoice.response} code={RESPONSE} />
          <p className="text-sm">
            {g.invoice.reference} <ExternalLink href={API_DOCS_URL}>{g.invoice.referenceLink}</ExternalLink>
          </p>
        </Step>

        <Step number={5} word={g.stepWord} title={g.live.title}>
          <p>
            <Rich text={g.live.text} />
          </p>
          <Numbered items={g.live.steps} shots={{ ...liveShots(g.live.images) }} />
          <ExternalLink href={ARCA_LOGIN_URL}>{g.arca.arcaLink}</ExternalLink>
        </Step>
      </div>

      <section className="mt-6 border-t border-border pt-10" aria-labelledby="problems">
        <h2 id="problems" className="text-xl font-semibold tracking-tight">
          {g.problems.title}
        </h2>
        <div className="mt-6 divide-y divide-border rounded-xl border border-border">
          {g.problems.items.map((item) => (
            <details key={item.q} className="group px-5 py-4">
              <summary className="cursor-pointer list-none text-[15px] font-medium marker:hidden">
                <span className="mr-2 inline-block text-subtle transition-transform group-open:rotate-90">›</span>
                {item.q}
              </summary>
              <p className="mt-2 pl-4 text-[15px] leading-relaxed text-muted">{item.a}</p>
            </details>
          ))}
        </div>
        <p className="mt-8 text-sm text-muted">
          {g.help(CONTACT_EMAIL).split(CONTACT_EMAIL)[0]}
          <a href={`mailto:${CONTACT_EMAIL}`} className="font-medium text-accent hover:underline">
            {CONTACT_EMAIL}
          </a>
          {g.help(CONTACT_EMAIL).split(CONTACT_EMAIL)[1]}
        </p>
      </section>
    </div>
  );
}
