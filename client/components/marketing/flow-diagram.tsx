import Image from "next/image";
import type { ReactNode } from "react";
import {
  ArrowDown,
  Cloud,
  Code2,
  FileText,
  Globe,
  Hash,
  KeyRound,
  Mail,
  QrCode,
  RefreshCw,
  Search,
  Store,
  Undo2,
} from "lucide-react";
import {
  siClaude,
  siCursor,
  siDotnet,
  siGo,
  siLaravel,
  siMercadopago,
  siN8n,
  siNodedotjs,
  siOpenjdk,
  siPhp,
  siPython,
  siTypescript,
  siWoocommerce,
  siWordpress,
} from "simple-icons";
import { cn } from "@/lib/utils";
import { BrandIcon } from "@/components/marketing/brand-icon";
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
 * The drawing is laid out on a 1000 x 460 grid and scales with its container (container query units).
 * u(n) turns a grid length into a CSS length; the particle layer is an SVG with the same grid as viewBox.
 */
const u = (n: number) => `${n / 10}cqw`;
const HUB = { x: 500, y: 200 };
const AUTHORITY = { x: 845, y: 200 };
const ORBIT_RADIUS = 118;

type Tile = { x: number; y: number; size: number; delay: number; title: string; content: ReactNode };

function tiles(labels: Labels): Tile[] {
  const lucide = (Icon: typeof Cloud, color: string) => <Icon className="h-[46%] w-[46%]" style={{ color }} aria-hidden />;
  return [
    { x: 60, y: 62, size: 58, delay: 0, title: labels.sources.tiendanube, content: lucide(Cloud, "#6f8cff") },
    { x: 152, y: 34, size: 50, delay: 0.7, title: labels.sources.woocommerce, content: <BrandIcon icon={siWoocommerce} className="h-[80%] w-[80%]" /> },
    { x: 238, y: 66, size: 58, delay: 1.3, title: labels.sources.mercadopago, content: <BrandIcon icon={siMercadopago} /> },
    { x: 330, y: 40, size: 44, delay: 0.4, title: "WordPress", content: <BrandIcon icon={siWordpress} /> },
    { x: 384, y: 108, size: 40, delay: 1.6, title: labels.sources.api, content: lucide(Code2, "#8fbaf0") },
    { x: 36, y: 148, size: 46, delay: 1.0, title: "Node.js", content: <BrandIcon icon={siNodedotjs} /> },
    { x: 122, y: 126, size: 54, delay: 0.2, title: "Python", content: <BrandIcon icon={siPython} /> },
    { x: 208, y: 150, size: 46, delay: 1.4, title: "PHP", content: <BrandIcon icon={siPhp} /> },
    { x: 296, y: 124, size: 52, delay: 0.6, title: labels.sources.agent, content: <BrandIcon icon={siClaude} /> },
    { x: 66, y: 224, size: 44, delay: 1.2, title: "Java", content: <BrandIcon icon={siOpenjdk} /> },
    { x: 146, y: 206, size: 52, delay: 0.3, title: ".NET", content: <BrandIcon icon={siDotnet} /> },
    { x: 236, y: 226, size: 44, delay: 0.9, title: "Go", content: <BrandIcon icon={siGo} /> },
    { x: 316, y: 202, size: 44, delay: 1.7, title: "Cursor", content: <BrandIcon icon={siCursor} /> },
    { x: 26, y: 294, size: 42, delay: 0.5, title: "TypeScript", content: <BrandIcon icon={siTypescript} /> },
    { x: 104, y: 288, size: 48, delay: 1.5, title: "Laravel", content: <BrandIcon icon={siLaravel} /> },
    { x: 190, y: 300, size: 44, delay: 0.1, title: "n8n", content: <BrandIcon icon={siN8n} /> },
    { x: 270, y: 284, size: 48, delay: 1.1, title: "Web", content: lucide(Globe, "#ededed") },
    { x: 352, y: 276, size: 42, delay: 0.8, title: "Store", content: lucide(Store, "#3fd13f") },
  ];
}

/** Where the particles leave the cloud: the centre of a tile on its right side. */
const STARTS = [
  { x: 352, y: 62, delay: 0, dur: 2.8 },
  { x: 322, y: 150, delay: 0.5, dur: 2.4 },
  { x: 404, y: 128, delay: 1.1, dur: 2.2 },
  { x: 338, y: 224, delay: 0.25, dur: 2.5 },
  { x: 373, y: 297, delay: 1.4, dur: 2.9 },
  { x: 294, y: 308, delay: 0.8, dur: 3.1 },
  { x: 267, y: 95, delay: 1.8, dur: 2.7 },
  { x: 258, y: 248, delay: 2.1, dur: 2.6 },
];
const OUT = [
  { y: 176, delay: 0.3 },
  { y: 192, delay: 1.0 },
  { y: 208, delay: 0.6 },
  { y: 224, delay: 1.4 },
];

function inPath(x: number, y: number) {
  const end = { x: HUB.x - 62, y: HUB.y + (y - HUB.y) * 0.12 };
  return `M${x} ${y} C ${x + (end.x - x) * 0.55} ${y}, ${end.x - 70} ${end.y}, ${end.x} ${end.y}`;
}

function outPath(y: number) {
  const startX = HUB.x + 62;
  const endX = AUTHORITY.x - ORBIT_RADIUS - 10;
  const endY = AUTHORITY.y + (y - AUTHORITY.y) * 0.5;
  return `M${startX} ${y} C ${startX + 60} ${y}, ${endX - 60} ${endY}, ${endX} ${endY}`;
}

/** A glowing particle with a short fading trail, travelling along a path. */
function Particle({ d, delay, dur, tone }: { d: string; delay: number; dur: number; tone: string }) {
  const trail = [
    { r: 3.4, opacity: 1, lag: 0 },
    { r: 2.8, opacity: 0.55, lag: 0.05 },
    { r: 2.2, opacity: 0.3, lag: 0.1 },
    { r: 1.6, opacity: 0.15, lag: 0.15 },
  ];
  return (
    <>
      {trail.map(({ r, opacity, lag }) => (
        <circle key={r} r={r} fill={tone} opacity="0" filter="url(#particle-glow)">
          <animateMotion dur={`${dur}s`} begin={`${delay + lag}s`} repeatCount="indefinite" path={d} />
          <animate
            attributeName="opacity"
            dur={`${dur}s`}
            begin={`${delay + lag}s`}
            repeatCount="indefinite"
            values={`0;${opacity};${opacity};0`}
            keyTimes="0;0.2;0.8;1"
          />
        </circle>
      ))}
    </>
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
  const orbit: { icon: typeof Cloud; title: string }[] = [
    { icon: FileText, title: labels.orbit.invoice },
    { icon: QrCode, title: labels.orbit.qr },
    { icon: Mail, title: labels.orbit.email },
    { icon: Undo2, title: labels.orbit.creditNote },
    { icon: Search, title: labels.orbit.registry },
    { icon: KeyRound, title: labels.orbit.certificate },
    { icon: Hash, title: labels.orbit.numbering },
    { icon: RefreshCw, title: labels.orbit.retries },
  ];
  return (
    <div className="hidden [container-type:inline-size] md:block" aria-hidden>
      <div className="relative w-full" style={{ height: u(460) }}>
        {/* Background glows */}
        <div
          className="pointer-events-none absolute rounded-full bg-[radial-gradient(closest-side,rgb(57_135_229/0.3),transparent)]"
          style={{ left: u(HUB.x - 240), top: u(HUB.y - 240), width: u(480), height: u(480) }}
        />
        <div
          className="pointer-events-none absolute rounded-full bg-[radial-gradient(closest-side,rgb(57_135_229/0.14),transparent)]"
          style={{ left: u(AUTHORITY.x - 190), top: u(AUTHORITY.y - 190), width: u(380), height: u(380) }}
        />

        {/* Particles, under the tiles so they seem to come out of the cloud */}
        <svg viewBox="0 0 1000 460" className="flow-dot absolute inset-0 h-full w-full">
          <defs>
            <filter id="particle-glow" x="-200%" y="-200%" width="500%" height="500%">
              <feGaussianBlur stdDeviation="2.2" result="blur" />
              <feMerge>
                <feMergeNode in="blur" />
                <feMergeNode in="blur" />
                <feMergeNode in="SourceGraphic" />
              </feMerge>
            </filter>
          </defs>
          {/* Two particles per route, half a lap apart */}
          {[0, 0.5].map((phase) =>
            STARTS.map((s) => (
              <Particle key={`in-${phase}-${s.x}-${s.y}`} d={inPath(s.x, s.y)} delay={s.delay + s.dur * phase} dur={s.dur} tone="#b9d7ff" />
            )),
          )}
          {[0, 0.5].map((phase) =>
            OUT.map((o) => (
              <Particle key={`out-${phase}-${o.y}`} d={outPath(o.y)} delay={o.delay + 1.9 * phase} dur={1.9} tone="#b9d7ff" />
            )),
          )}
        </svg>

        {/* The left cloud: where the company sells */}
        {tiles(labels).map((tile) => (
          <div
            key={tile.title}
            title={tile.title}
            className="flow-float absolute grid place-items-center rounded-[26%] border border-white/[0.07] bg-[#141414] shadow-[0_12px_30px_-12px_rgb(0_0_0/0.9),inset_0_1px_0_rgb(255_255_255/0.04)]"
            style={{ left: u(tile.x), top: u(tile.y), width: u(tile.size), height: u(tile.size), animationDelay: `${tile.delay}s` }}
          >
            {tile.content}
          </div>
        ))}

        {/* FisKit */}
        {[96, 126].map((r) => (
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
          { x: 215, text: labels.where },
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

const SOURCES: { key: keyof Labels["sources"]; icon: ReactNode }[] = [
  { key: "tiendanube", icon: <Cloud className="h-3.5 w-3.5 text-[#6f8cff]" aria-hidden /> },
  { key: "woocommerce", icon: <BrandIcon icon={siWoocommerce} className="h-6 w-6" /> },
  { key: "mercadopago", icon: <BrandIcon icon={siMercadopago} /> },
  { key: "api", icon: <Code2 className="h-3.5 w-3.5 text-[#8fbaf0]" aria-hidden /> },
  { key: "agent", icon: <BrandIcon icon={siClaude} /> },
];

/** On phones the same story reads top to bottom. */
function Mobile({ labels }: { labels: Labels }) {
  const card = "rounded-xl border border-border bg-surface px-4 py-3 text-center";
  return (
    <div className="flex flex-col items-center gap-3 md:hidden" aria-hidden>
      <p className="text-xs text-muted">{labels.where}</p>
      <ul className="flex flex-wrap justify-center gap-2">
        {SOURCES.map((source) => (
          <li key={source.key} className="flex items-center gap-2 rounded-full border border-border bg-surface py-1 pl-1 pr-3 text-[13px]">
            <span className="grid h-7 w-7 place-items-center rounded-full bg-[#141414]">{source.icon}</span>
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
