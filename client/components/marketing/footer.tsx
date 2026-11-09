import { API_DOCS_URL, CONTACT_EMAIL } from "@/lib/public-api";
import Link from "next/link";
import { Logo } from "@/components/brand/logo";
import { getMessages } from "@/lib/i18n/server";

export async function Footer() {
  const { t } = await getMessages();
  const f = t.marketing.footer;
  const columns = [
    {
      title: f.product,
      links: [
        { href: "/#product", text: f.features },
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
  ];
  return (
    <footer className="border-t border-border">
      <div className="mx-auto grid max-w-6xl gap-10 px-4 py-14 sm:px-6 md:grid-cols-[1.5fr_repeat(3,1fr)]">
        <div>
          <Logo />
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
        <p className="mx-auto max-w-6xl px-4 py-6 text-xs text-subtle sm:px-6">
          {f.disclaimer}
        </p>
      </div>
    </footer>
  );
}
