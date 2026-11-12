import Image from "next/image";
import type { CSSProperties, ReactNode } from "react";
import {
  ArrowDown,
  Bot,
  Code2,
  FileText,
  Globe,
  Hash,
  KeyRound,
  Mail,
  QrCode,
  RefreshCw,
  Search,
  Smartphone,
  Store,
  Undo2,
  Webhook,
} from "lucide-react";
import { cn } from "@/lib/utils";
import iconLight from "@/public/brand/icon-light.png";

type Labels = {
  sources: { tiendanube: string; woocommerce: string; mercadopago: string; api: string; agent: string };
  hub: string;
  hubDetail: string;
  authority: string;
  authorityDetail: string;
  customer: string;
  customerDetail: string;
  cae: string;
  pdf: string;
  caption: string;
  where: string;
  work: string;
  result: string;
  orbit: { invoice: string; qr: string; email: string; creditNote: string; registry: string; certificate: string; numbering: string; retries: string };
};

/*
 * The drawing is laid out on a 1000 x 460 grid and scales with its container (container query units), so the
 * streak angles stay right at any width. u(n) turns a grid length into a CSS length.
 */
const u = (n: number) => `${n / 10}cqw`;
const HUB = { x: 500, y: 200 };
const AUTHORITY = { x: 845, y: 200 };

type Tile = { x: number; y: number; size: number; delay: number; content: ReactNode; className?: string; title: string };

function badge(text: string, background: string, color = "#fff") {
  return (
    <span className="grid h-full w-full place-items-center rounded-[inherit] text-[1.2cqw] font-bold" style={{ background, color }}>
      {text}
    </span>
  );
}

function icon(Icon: typeof Store, color = "text-foreground") {
  return <Icon className={cn("h-[45%] w-[45%]", color)} aria-hidden />;
}

function tiles(labels: Labels): Tile[] {
  return [
    { x: 40, y: 70, size: 52, delay: 0, title: labels.sources.tiendanube, content: badge("TN", "#2c3357") },
    { x: 118, y: 40, size: 44, delay: 0.6, title: "Node.js", content: badge("JS", "#1f2a1c", "#7fd16b") },
    { x: 190, y: 82, size: 50, delay: 1.2, title: labels.sources.woocommerce, content: badge("Woo", "#7f54b3") },
    { x: 262, y: 48, size: 42, delay: 0.3, title: "Python", content: badge("Py", "#1c2a3a", "#ffd43b") },
    { x: 90, y: 140, size: 46, delay: 0.9, title: labels.sources.api, content: icon(Code2, "text-accent") },
    { x: 160, y: 156, size: 54, delay: 1.5, title: labels.sources.mercadopago, content: badge("MP", "#00b1ea") },
    { x: 240, y: 128, size: 44, delay: 0.2, title: "PHP", content: badge("php", "#2a2b45", "#a5a8e6") },
    { x: 30, y: 200, size: 44, delay: 1.1, title: "Web", content: icon(Globe) },
    { x: 300, y: 178, size: 48, delay: 0.7, title: labels.sources.agent, content: icon(Bot, "text-accent") },
    { x: 110, y: 222, size: 42, delay: 0.4, title: "Java", content: badge("J", "#3a2414", "#f89820") },
    { x: 200, y: 236, size: 50, delay: 1.3, title: "Tu tienda", content: icon(Store, "text-good") },
    { x: 60, y: 286, size: 48, delay: 0.8, title: ".NET", content: badge("C#", "#512bd4") },
    { x: 140, y: 300, size: 42, delay: 0.1, title: "Go", content: badge("Go", "#0f2d36", "#00add8") },
    { x: 270, y: 262, size: 42, delay: 1.0, title: "Webhooks", content: icon(Webhook) },
    { x: 220, y: 320, size: 46, delay: 0.5, title: "App", content: icon(Smartphone) },
    { x: 310, y: 108, size: 40, delay: 1.4, title: "MCP", content: badge("AI", "#ededed", "#0a0a0a") },
  ];
}

/** Light streaks from the left cloud into FisKit, and from FisKit out to ARCA. */
const IN_STREAKS = [
  { x: 200, y: 110, delay: 0 },
  { x: 230, y: 175, delay: 0.55 },
  { x: 215, y: 215, delay: 1.1 },
  { x: 235, y: 265, delay: 0.3 },
  { x: 195, y: 320, delay: 0.85 },
  { x: 250, y: 60, delay: 1.4 },
  { x: 180, y: 160, delay: 1.75 },
];
const OUT_STREAKS = [
  { x: 560, y: 168, delay: 0.2 },
  { x: 565, y: 190, delay: 0.9 },
  { x: 565, y: 212, delay: 0.5 },
  { x: 560, y: 234, delay: 1.25 },
  { x: 570, y: 200, delay: 1.6 },
];

function Streak({ from, to, stop, delay, width }: { from: { x: number; y: number }; to: { x: number; y: number }; stop: number; delay: number; width: number }) {
  const dx = to.x - from.x;
  const dy = to.y - from.y;
  const angle = (Math.atan2(dy, dx) * 180) / Math.PI;
  const distance = Math.hypot(dx, dy) - stop - width;
  return (
    <div
      className="absolute origin-left"
      style={{ left: u(from.x), top: u(from.y), transform: `rotate(${angle}deg)` }}
    >
      <span
        className="flow-streak block rounded-full"
        style={{ width: u(width), "--travel": u(Math.max(distance, 10)), animationDelay: `${delay}s` } as CSSProperties}
      />
    </div>
  );
}

/**
 * How FisKit works, drawn: wherever the company sells sends the sale to FisKit, which gets the CAE from ARCA
 * and emails the PDF to the customer. With reduced motion the drawing stands still.
 */
export function FlowDiagram({ labels }: { labels: Labels }) {
  return (
    <figure className="animate-enter-slow relative mx-auto mt-14 max-w-5xl">
      <figcaption className="sr-only">{labels.caption}</figcaption>
      <Desktop labels={labels} />
      <Mobile labels={labels} />
    </figure>
  );
}

function Desktop({ labels }: { labels: Labels }) {
  const orbit: { icon: typeof Store; title: string }[] = [
    { icon: FileText, title: labels.orbit.invoice },
    { icon: QrCode, title: labels.orbit.qr },
    { icon: Mail, title: labels.orbit.email },
    { icon: Undo2, title: labels.orbit.creditNote },
    { icon: Search, title: labels.orbit.registry },
    { icon: KeyRound, title: labels.orbit.certificate },
    { icon: Hash, title: labels.orbit.numbering },
    { icon: RefreshCw, title: labels.orbit.retries },
  ];
  const ORBIT_RADIUS = 118;
  return (
    <div className="hidden [container-type:inline-size] md:block" aria-hidden>
      <div className="relative w-full" style={{ height: u(460) }}>
        {/* Background glows */}
        <div
          className="pointer-events-none absolute rounded-full bg-[radial-gradient(closest-side,rgb(57_135_229/0.28),transparent)]"
          style={{ left: u(HUB.x - 230), top: u(HUB.y - 230), width: u(460), height: u(460) }}
        />
        <div
          className="pointer-events-none absolute rounded-full bg-[radial-gradient(closest-side,rgb(57_135_229/0.14),transparent)]"
          style={{ left: u(AUTHORITY.x - 190), top: u(AUTHORITY.y - 190), width: u(380), height: u(380) }}
        />

        {/* Streaks into FisKit and out to ARCA */}
        {IN_STREAKS.map((s) => (
          <Streak key={`in-${s.x}-${s.y}`} from={s} to={HUB} stop={70} delay={s.delay} width={110} />
        ))}
        {OUT_STREAKS.map((s) => (
          <Streak key={`out-${s.x}-${s.y}`} from={s} to={{ x: AUTHORITY.x, y: s.y + (AUTHORITY.y - s.y) * 0.6 }} stop={128} delay={s.delay} width={80} />
        ))}

        {/* The left cloud: where the company sells */}
        {tiles(labels).map((tile) => (
          <div
            key={tile.title}
            title={tile.title}
            className={cn(
              "flow-float absolute grid place-items-center overflow-hidden rounded-[22%] border border-border bg-surface shadow-[0_10px_30px_-10px_rgb(0_0_0/0.9)]",
              tile.className,
            )}
            style={{ left: u(tile.x), top: u(tile.y), width: u(tile.size), height: u(tile.size), animationDelay: `${tile.delay}s` }}
          >
            {tile.content}
          </div>
        ))}

        {/* FisKit */}
        {[96, 124].map((r) => (
          <div
            key={r}
            className="flow-ring absolute rounded-full border border-accent/25"
            style={{ left: u(HUB.x - r), top: u(HUB.y - r), width: u(r * 2), height: u(r * 2) }}
          />
        ))}
        <div
          className="absolute grid place-items-center rounded-[26%] bg-gradient-to-br from-[#4f9cf0] to-[#1b4f9c] shadow-[0_0_60px_rgb(57_135_229/0.55)]"
          style={{ left: u(HUB.x - 58), top: u(HUB.y - 70), width: u(116), height: u(116) }}
        >
          <Image src={iconLight} alt="" width={64} height={64} style={{ width: u(64), height: u(64) }} />
        </div>
        <p
          className="absolute -translate-x-1/2 font-semibold tracking-tight"
          style={{ left: u(HUB.x), top: u(HUB.y + 56), fontSize: u(26) }}
        >
          {labels.hub}
        </p>

        {/* ARCA and what gets solved on the way */}
        <div
          className="absolute rounded-full border border-dashed border-border-strong"
          style={{ left: u(AUTHORITY.x - ORBIT_RADIUS), top: u(AUTHORITY.y - ORBIT_RADIUS), width: u(ORBIT_RADIUS * 2), height: u(ORBIT_RADIUS * 2) }}
        />
        {orbit.map(({ icon: Icon, title }, i) => {
          const angle = (i / orbit.length) * 2 * Math.PI - Math.PI / 2;
          const x = AUTHORITY.x + Math.cos(angle) * ORBIT_RADIUS;
          const y = AUTHORITY.y + Math.sin(angle) * ORBIT_RADIUS;
          return (
            <div
              key={title}
              title={title}
              className="absolute grid place-items-center rounded-[28%] border border-accent/30 bg-background"
              style={{ left: u(x - 21), top: u(y - 21), width: u(42), height: u(42) }}
            >
              <Icon className="h-[45%] w-[45%] text-[#8fbaf0]" aria-hidden />
            </div>
          );
        })}
        <div
          className="absolute grid place-items-center rounded-[18%] border border-accent/40 bg-background shadow-[0_0_40px_rgb(57_135_229/0.25)]"
          style={{ left: u(AUTHORITY.x - 64), top: u(AUTHORITY.y - 40), width: u(128), height: u(80) }}
        >
          <span className="font-semibold tracking-tight" style={{ fontSize: u(28) }}>
            {labels.authority}
          </span>
        </div>

        {/* What each part is */}
        {[
          { x: 185, text: labels.where },
          { x: HUB.x, text: labels.work },
          { x: AUTHORITY.x, text: labels.result },
        ].map(({ x, text }) => (
          <p
            key={text}
            className="absolute -translate-x-1/2 text-center text-muted"
            style={{ left: u(x), top: u(395), width: u(270), fontSize: `max(12px, ${u(14)})`, lineHeight: 1.4 }}
          >
            {text}
          </p>
        ))}
      </div>
    </div>
  );
}

const SOURCES = [
  { key: "tiendanube", badge: "TN", color: "#2c3357", text: "#fff" },
  { key: "woocommerce", badge: "Woo", color: "#7f54b3", text: "#fff" },
  { key: "mercadopago", badge: "MP", color: "#00b1ea", text: "#fff" },
  { key: "api", badge: "{ }", color: "#232323", text: "#ededed" },
  { key: "agent", badge: "AI", color: "#ededed", text: "#0a0a0a" },
] as const;

/** On phones the same story reads top to bottom. */
function Mobile({ labels }: { labels: Labels }) {
  const card = "rounded-xl border border-border bg-surface px-4 py-3 text-center";
  return (
    <div className="flex flex-col items-center gap-3 md:hidden" aria-hidden>
      <p className="text-xs text-muted">{labels.where}</p>
      <ul className="flex flex-wrap justify-center gap-2">
        {SOURCES.map((source) => (
          <li key={source.key} className="flex items-center gap-2 rounded-full border border-border bg-surface py-1 pl-1 pr-3 text-[13px]">
            <span
              className="grid h-6 min-w-6 place-items-center rounded-full px-1 text-[9px] font-bold"
              style={{ background: source.color, color: source.text }}
            >
              {source.badge}
            </span>
            {labels.sources[source.key]}
          </li>
        ))}
      </ul>
      <ArrowDown className="flow-bounce h-5 w-5 text-accent" />
      <div className={cn(card, "flex w-full max-w-xs flex-col items-center gap-2 border-accent/40 py-4 shadow-[0_0_40px_rgb(57_135_229/0.25)]")}>
        <span className="grid h-14 w-14 place-items-center rounded-2xl bg-gradient-to-br from-[#4f9cf0] to-[#1b4f9c]">
          <Image src={iconLight} alt="" width={32} height={32} className="h-8 w-8" />
        </span>
        <p className="text-base font-semibold">{labels.hub}</p>
        <p className="text-xs text-muted">{labels.hubDetail}</p>
      </div>
      <ArrowDown className="flow-bounce h-5 w-5 text-accent" />
      <div className="grid w-full grid-cols-2 gap-3">
        <div className={card}>
          <p className="font-semibold">{labels.authority}</p>
          <p className="mt-1 text-xs text-muted">{labels.authorityDetail}</p>
        </div>
        <div className={card}>
          <p className="font-semibold">{labels.customer}</p>
          <p className="mt-1 text-xs text-muted">{labels.customerDetail}</p>
        </div>
      </div>
    </div>
  );
}
