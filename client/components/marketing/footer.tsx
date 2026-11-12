import { API_DOCS_URL, CONTACT_EMAIL } from "@/lib/public-api";
import Link from "next/link";
import { Logo } from "@/components/brand/logo";
import { Globe } from "lucide-react";
import { getMessages } from "@/lib/i18n/server";

const AUTHOR = "FisKit";
const GITHUB_URL = "https://github.com/fiskitapp";
const PORTFOLIO_URL = "https://fidelgenre.com";
const DEVELOPER = "Fidel Genre";

/** GitHub mark (lucide no longer ships brand icons). */
function GithubIcon() {
  return (
    <svg viewBox="0 0 16 16" className="h-4 w-4" fill="currentColor" aria-hidden>
      <path d="M8 0C3.58 0 0 3.58 0 8c0 3.54 2.29 6.53 5.47 7.59.4.07.55-.17.55-.38 0-.19-.01-.82-.01-1.49-2.01.37-2.53-.49-2.69-.94-.09-.23-.48-.94-.82-1.13-.28-.15-.68-.52-.01-.53.63-.01 1.08.58 1.23.82.72 1.21 1.87.87 2.33.66.07-.52.28-.87.51-1.07-1.78-.2-3.64-.89-3.64-3.95 0-.87.31-1.59.82-2.15-.08-.2-.36-1.02.08-2.12 0 0 .67-.21 2.2.82.64-.18 1.32-.27 2-.27.68 0 1.36.09 2 .27 1.53-1.04 2.2-.82 2.2-.82.44 1.1.16 1.92.08 2.12.51.56.82 1.27.82 2.15 0 3.07-1.87 3.75-3.65 3.95.29.25.54.73.54 1.48 0 1.07-.01 1.93-.01 2.2 0 .21.15.46.55.38A8.013 8.013 0 0016 8c0-4.42-3.58-8-8-8z" />
    </svg>
  );
}

export async function Footer() {
  const { t } = await getMessages();
  const f = t.marketing.footer;
  const columns = [
    {
      title: f.product,
      links: [
        { href: "/#product", text: f.features },
        { href: "/#integrations", text: f.integrations },
        { href: "/#pricing", text: f.pricing },
        { href: "/dashboard", text: f.dashboard },
      ],
    },
    {
      title: f.developers,
      links: [
        { href: "/developers", text: f.developerGuide },
        { href: API_DOCS_URL, text: f.apiReference },
        { href: "/guide", text: f.gettingStarted },
        { href: "/dashboard/logs", text: f.logs },
      ],
    },
    {
      title: f.help,
      links: [
        { href: "/guide", text: f.guide },
        { href: "/#faq", text: f.faq },
        { href: `mailto:${CONTACT_EMAIL}`, text: CONTACT_EMAIL },
      ],
    },
    {
      title: f.legal,
      links: [
        { href: "/terms", text: f.terms },
        { href: "/privacy", text: f.privacy },
        { href: "/security", text: f.security },
      ],
    },
  ];
  return (
    <footer className="border-t border-border">
      <div className="mx-auto grid max-w-6xl gap-10 px-4 py-14 sm:px-6 sm:grid-cols-2 md:grid-cols-[1.5fr_repeat(4,1fr)]">
        <div>
          <Link href="/" aria-label={t.common.home} className="inline-block">
            <Logo />
          </Link>
          <p className="mt-4 max-w-xs text-sm text-muted">{f.tagline}</p>
        </div>
        {columns.map((column) => (
          <div key={column.title}>
            <p className="text-sm font-medium">{column.title}</p>
            <ul className="mt-4 space-y-2.5">
              {column.links.map((link) => (
                <li key={link.text}>
                  <Link href={link.href} className="text-sm text-muted transition-colors hover:text-foreground">
                    {link.text}
                  </Link>
                </li>
              ))}
            </ul>
          </div>
        ))}
      </div>
      <div className="border-t border-border">
        <div className="mx-auto flex max-w-6xl flex-col gap-3 px-4 py-6 text-xs text-subtle sm:flex-row sm:items-center sm:justify-between sm:px-6">
          <p>{f.disclaimer}</p>
          <p className="flex shrink-0 items-center gap-2">
            <span>
              {f.madeBy}{" "}
              <a href={GITHUB_URL} target="_blank" rel="noreferrer" className="text-muted hover:text-foreground">
                {AUTHOR}
              </a>
              {" · "}
              {f.developedBy}{" "}
              <a href={PORTFOLIO_URL} target="_blank" rel="noreferrer" className="whitespace-nowrap text-muted hover:text-foreground">
                {DEVELOPER}
              </a>
            </span>
            <a href={GITHUB_URL} target="_blank" rel="noreferrer" aria-label="GitHub" title="GitHub" className="text-muted transition-colors hover:text-foreground">
              <GithubIcon />
            </a>
            <a href={PORTFOLIO_URL} target="_blank" rel="noreferrer" aria-label={f.portfolio} title={f.portfolio} className="text-muted transition-colors hover:text-foreground">
              <Globe className="h-4 w-4" aria-hidden />
            </a>
          </p>
        </div>
      </div>
    </footer>
  );
}
