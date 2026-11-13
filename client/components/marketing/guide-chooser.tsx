import Link from "next/link";
import { Code2, Store } from "lucide-react";
import { cn } from "@/lib/utils";
import { getMessages } from "@/lib/i18n/server";

/** The two ways to use the product, at the top of each guide: the current one is marked. */
export async function GuideChooser({ current }: { current: "noCode" | "api" }) {
  const { t } = await getMessages();
  const c = t.guideChooser;
  const options = [
    { key: "noCode", href: "/guide/mercado-pago", icon: Store, ...c.noCode },
    { key: "api", href: "/guide", icon: Code2, ...c.api },
  ] as const;
  return (
    <nav aria-label={c.label} className="mt-8 grid max-w-3xl gap-3 sm:grid-cols-2">
      {options.map(({ key, href, icon: Icon, title, text }) => {
        const selected = key === current;
        return (
          <Link
            key={key}
            href={href}
            aria-current={selected ? "page" : undefined}
            className={cn(
              "flex gap-3 rounded-xl border p-4 transition-colors",
              selected ? "border-accent/60 bg-accent/[0.07]" : "border-border bg-surface hover:border-border-strong",
            )}
          >
            <Icon className={cn("mt-0.5 h-5 w-5 shrink-0", selected ? "text-accent" : "text-subtle")} aria-hidden />
            <span>
              <span className="flex items-center gap-2 text-sm font-medium text-foreground">
                {title}
                {selected && <span className="rounded-full border border-accent/40 px-2 py-0.5 text-[11px] text-accent">{c.current}</span>}
              </span>
              <span className="mt-1 block text-[13px] leading-relaxed text-muted">{text}</span>
            </span>
          </Link>
        );
      })}
    </nav>
  );
}
