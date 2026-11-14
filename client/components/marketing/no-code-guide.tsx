import { Check, TriangleAlert } from "lucide-react";
import { getMessages } from "@/lib/i18n/server";
import { CONTACT_EMAIL } from "@/lib/public-api";
import { GuideChooser } from "@/components/marketing/guide-chooser";
import {
  ARCA_LOGIN_URL,
  ExternalLink,
  fiskitRequestImage,
  fiskitTestImage,
  InternalLink,
  liveShots,
  Numbered,
  Rich,
  Step,
} from "@/components/marketing/guide";
import delegationCuitImage from "@/public/guide/rel-del-cuit.png";
import delegationConfirmImage from "@/public/guide/rel-del-confirmar.png";

/**
 * For people who do not program: connect ARCA in production, fill in the company details and connect
 * Mercado Pago, so every payment is invoiced on its own. Reuses the API guide's production screenshots.
 */
export async function NoCodeGuide() {
  const { t } = await getMessages();
  const g = t.guideNoCode;
  const api = t.guide;
  const live = liveShots(api.live.images);
  // FisKit's step 1, the three ARCA production steps (same texts as the API guide) and the connection test
  const arcaSteps = [g.arca.request, ...api.live.steps.slice(0, 3), g.arca.test];
  const delegation = g.arca.delegation;
  return (
    <div className="mx-auto max-w-6xl px-4 pb-24 pt-16 sm:px-6 [&_p]:max-w-3xl">
      <header className="max-w-2xl">
        <p className="font-mono text-xs uppercase tracking-[0.18em] text-accent">{g.label}</p>
        <h1 className="mt-3 text-balance text-4xl font-semibold tracking-tight">{g.title}</h1>
        <p className="mt-4 text-pretty text-muted">{g.description}</p>
      </header>

      <GuideChooser current="noCode" />

      <div className="mt-10 grid max-w-5xl gap-4 lg:grid-cols-2">
        <div className="rounded-xl border border-border bg-surface p-6">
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
        <div className="rounded-xl border border-border bg-surface p-6">
          <h2 className="text-sm font-medium">{g.needs.title}</h2>
          <ul className="mt-4 flex flex-col gap-3">
            {g.needs.items.map((item, i) => (
              <li key={i} className="flex gap-3 text-[15px] leading-relaxed text-muted">
                <span className="mt-2.5 h-1.5 w-1.5 shrink-0 rounded-full bg-accent" aria-hidden />
                <span>
                  <Rich text={item} />
                </span>
              </li>
            ))}
          </ul>
        </div>
      </div>

      <div className="mt-12">
        <Step number={1} word={api.stepWord} title={g.account.title}>
          <p>
            <Rich text={g.account.text} />
          </p>
          <InternalLink href="/signup">{api.account.link}</InternalLink>
        </Step>

        <Step number={2} word={api.stepWord} title={g.arca.title}>
          <p>
            <Rich text={g.arca.text} />
          </p>
          <Numbered
            items={arcaSteps}
            shots={{
              0: [{ src: fiskitRequestImage, alt: api.arca.images.fiskitRequest }],
              1: live[0],
              2: live[1],
              3: live[2],
              4: [{ src: fiskitTestImage, alt: api.arca.images.fiskitTest }],
            }}
          />
          <p className="text-xs text-subtle">{api.arca.sampleData}</p>
          {/* The other way in, folded so it does not get in the way of the main one */}
          <details id="authorize-fiskit" className="group rounded-xl border border-border bg-surface/60 px-5 py-4">
            <summary className="cursor-pointer list-none text-[15px] font-medium marker:hidden">
              <span className="mr-2 inline-block text-subtle transition-transform group-open:rotate-90">›</span>
              {delegation.title}
            </summary>
            <div className="mt-4 flex flex-col gap-5">
              <p className="text-[15px] leading-relaxed text-muted">
                <Rich text={delegation.intro} />
              </p>
              <Numbered
                items={delegation.steps}
                shots={{
                  1: live[1].slice(0, 3),
                  2: [
                    live[1][3],
                    { src: delegationCuitImage, alt: delegation.images.cuit },
                    { src: delegationConfirmImage, alt: delegation.images.confirm },
                  ],
                  3: live[2],
                }}
              />
            </div>
          </details>
          <ExternalLink href={ARCA_LOGIN_URL}>{api.arca.arcaLink}</ExternalLink>
        </Step>

        <Step number={3} word={api.stepWord} title={g.company.title}>
          <p>
            <Rich text={g.company.text} />
          </p>
          <InternalLink href="/dashboard/company">{g.company.link}</InternalLink>
        </Step>

        <Step number={4} word={api.stepWord} title={g.mercadopago.title}>
          <p>
            <Rich text={g.mercadopago.text} />
          </p>
          <Numbered items={g.mercadopago.steps} />
          <p className="flex gap-2 rounded-lg border border-warning/30 bg-warning/[0.07] px-4 py-3 text-sm">
            <TriangleAlert className="mt-0.5 h-4 w-4 shrink-0 text-warning" aria-hidden />
            <span>
              <Rich text={g.mercadopago.twice} />
            </span>
          </p>
          <InternalLink href="/dashboard/integrations">{g.mercadopago.link}</InternalLink>
        </Step>

        <Step number={5} word={api.stepWord} title={g.done.title}>
          <ul className="flex flex-col gap-3">
            {g.done.items.map((item, i) => (
              <li key={i} className="flex gap-3 text-[15px] leading-relaxed text-muted">
                <Check className="mt-1 h-4 w-4 shrink-0 text-good" aria-hidden />
                <span>
                  <Rich text={item} />
                </span>
              </li>
            ))}
          </ul>
        </Step>
      </div>

      <section className="mt-6 border-t border-border pt-10" aria-labelledby="problems">
        <h2 id="problems" className="text-xl font-semibold tracking-tight">
          {api.problems.title}
        </h2>
        <div className="mt-6 max-w-3xl divide-y divide-border rounded-xl border border-border">
          {g.problems.map((item) => (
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
          {api.help(CONTACT_EMAIL).split(CONTACT_EMAIL)[0]}
          <a href={`mailto:${CONTACT_EMAIL}`} className="font-medium text-accent hover:underline">
            {CONTACT_EMAIL}
          </a>
          {api.help(CONTACT_EMAIL).split(CONTACT_EMAIL)[1]}
        </p>
      </section>
    </div>
  );
}
