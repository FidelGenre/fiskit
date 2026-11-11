import { LEGAL_UPDATED, type LegalDocument } from "@/lib/legal";
import { getMessages } from "@/lib/i18n/server";

/** A legal document: title, last update and numbered sections, in a narrow readable column. */
export async function LegalPage({ document }: { document: LegalDocument }) {
  const { locale, t } = await getMessages();
  const updated = new Intl.DateTimeFormat(locale === "es" ? "es-AR" : "en-US", { dateStyle: "long", timeZone: "UTC" }).format(
    new Date(`${LEGAL_UPDATED}T00:00:00Z`),
  );
  return (
    <article className="mx-auto max-w-3xl px-4 pb-24 pt-16 sm:px-6">
      <header>
        <p className="font-mono text-xs uppercase tracking-[0.18em] text-accent">{t.marketing.footer.legal}</p>
        <h1 className="mt-3 text-balance text-4xl font-semibold tracking-tight">{document.title}</h1>
        <p className="mt-3 text-sm text-subtle">{t.legal.updated(updated)}</p>
      </header>
      <div className="mt-10 flex flex-col gap-4 text-[15px] leading-relaxed text-muted">
        {document.intro.map((paragraph) => (
          <p key={paragraph}>{paragraph}</p>
        ))}
      </div>
      {document.sections.map((section) => (
        <section key={section.heading} className="mt-10">
          <h2 className="text-lg font-semibold tracking-tight text-foreground">{section.heading}</h2>
          <div className="mt-3 flex flex-col gap-3 text-[15px] leading-relaxed text-muted">
            {section.paragraphs?.map((paragraph) => (
              <p key={paragraph}>{paragraph}</p>
            ))}
            {section.items && (
              <ul className="flex flex-col gap-2.5">
                {section.items.map((item) => (
                  <li key={item} className="flex gap-3">
                    <span className="mt-2.5 h-1 w-1 shrink-0 rounded-full bg-subtle" aria-hidden />
                    <span className="min-w-0">{item}</span>
                  </li>
                ))}
              </ul>
            )}
            {section.after?.map((paragraph) => (
              <p key={paragraph}>{paragraph}</p>
            ))}
          </div>
        </section>
      ))}
    </article>
  );
}
