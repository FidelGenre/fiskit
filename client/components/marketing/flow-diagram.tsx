import Image from "next/image";
import type { CSSProperties, ReactNode } from "react";
import {
  Bot,
  Cloud,
  Code2,
  LayoutDashboard,
  Mail,
  RefreshCw,
  Search,
  type LucideIcon,
} from "lucide-react";
import {
  siDotnet,
  siGo,
  siLaravel,
  siMercadopago,
  siNodedotjs,
  siPhp,
  siPython,
  siTypescript,
  siWoocommerce,
  type SimpleIcon,
} from "simple-icons";
import { cn } from "@/lib/utils";
import iconLight from "@/public/brand/icon-light.png";

export type FlowLabels = {
  sources: {
    tiendanube: string;
    woocommerce: string;
    mercadopago: string;
    api: string;
    agent: string;
  };
  hub: string;
  hubDetail: string;
  authority: string;
  authorityDetail: string;
  customer: string;
  customerDetail: string;
  caption: string;
  tagline: string;
  invoice: {
    types: string[];
    issuer: string;
    number: string;
    date: string;
    customer: string;
    customerValue: string;
    total: string;
    stamp: string;
    after: string[];
  };
};

/** A Simple Icons brand mark; near-black marks are drawn light so they read on the dark tiles. */
function Mark({ icon, className }: { icon: SimpleIcon; className?: string }) {
  const dark = ["000000", "191919"].includes(icon.hex.toUpperCase());
  return (
    <svg viewBox="0 0 24 24" className={className} aria-hidden>
      <path d={icon.path} fill={dark ? "#ededed" : `#${icon.hex}`} />
    </svg>
  );
}

type Tile = {
  x: number;
  y: number;
  size: number;
  title: string;
  icon: ReactNode;
  main?: boolean;
};

/** Positions in percent of the cluster box; the five main ones send the comets. */
function tiles(labels: FlowLabels): Tile[] {
  const glyph = (Icon: LucideIcon, color: string) => (
    <Icon
      className="h-[48%] w-[48%]"
      style={{ color }}
      strokeWidth={1.8}
      aria-hidden
    />
  );
  // Main tiles near the text; the faint ones spread out to the screen edge, where the cluster fades away.
  // Spaced so every name fits under its tile without touching another one.
  return [
    {
      x: 58,
      y: 13,
      size: 80,
      main: true,
      title: labels.sources.tiendanube,
      icon: glyph(Cloud, "#8aa4ff"),
    },
    {
      x: 30,
      y: 36,
      size: 80,
      main: true,
      title: labels.sources.woocommerce,
      icon: <Mark icon={siWoocommerce} className="h-[78%] w-[78%]" />,
    },
    {
      x: 70,
      y: 40,
      size: 80,
      main: true,
      title: labels.sources.mercadopago,
      icon: <Mark icon={siMercadopago} className="h-[58%] w-[58%]" />,
    },
    {
      x: 40,
      y: 64,
      size: 80,
      main: true,
      title: labels.sources.api,
      icon: glyph(Code2, "#9cc3f3"),
    },
    {
      x: 74,
      y: 74,
      size: 80,
      main: true,
      title: labels.sources.agent,
      icon: glyph(Bot, "#f2f2f2"),
    },
    {
      x: 88,
      y: 8,
      size: 46,
      title: "Node.js",
      icon: <Mark icon={siNodedotjs} className="h-[52%] w-[52%]" />,
    },
    {
      x: 24,
      y: 11,
      size: 48,
      title: "Python",
      icon: <Mark icon={siPython} className="h-[52%] w-[52%]" />,
    },
    {
      x: 93,
      y: 25,
      size: 44,
      title: "PHP",
      icon: <Mark icon={siPhp} className="h-[62%] w-[62%]" />,
    },
    {
      x: 7,
      y: 27,
      size: 46,
      title: "Laravel",
      icon: <Mark icon={siLaravel} className="h-[52%] w-[52%]" />,
    },
    {
      x: 10,
      y: 54,
      size: 46,
      title: ".NET",
      icon: <Mark icon={siDotnet} className="h-[60%] w-[60%]" />,
    },
    {
      x: 94,
      y: 57,
      size: 44,
      title: "Go",
      icon: <Mark icon={siGo} className="h-[64%] w-[64%]" />,
    },
    {
      x: 13,
      y: 80,
      size: 44,
      title: "TypeScript",
      icon: <Mark icon={siTypescript} className="h-[50%] w-[50%]" />,
    },
  ];
}

/** Where the company sells: brand tiles with their names, the main ones larger and in front. */
export function SourceCluster({
  labels,
  className,
}: {
  labels: FlowLabels;
  className?: string;
}) {
  return (
    <div
      className={cn(
        "relative h-[540px] [mask-image:linear-gradient(to_right,transparent,black_38%)]",
        className,
      )}
      aria-hidden
    >
      {tiles(labels).map((tile) => (
        <div
          key={tile.title}
          className={cn(
            "absolute -translate-x-1/2 -translate-y-1/2",
            tile.main ? "z-10" : "opacity-70",
          )}
          style={{ left: `${tile.x}%`, top: `${tile.y}%` }}
        >
          <div
            className="flow-float relative"
            style={{
              animationDelay: `${-(tile.x + tile.y) % 5}s`,
              animationDuration: `${4 + ((tile.x * 7) % 3)}s`,
            }}
          >
            <div
              title={tile.title}
              data-beam-source={tile.main ? "" : undefined}
              className={cn(
                "grid place-items-center rounded-[26%] border",
                tile.main
                  ? "border-white/15 bg-[#191919] shadow-[0_14px_34px_-10px_rgb(0_0_0/0.95),inset_0_1px_0_rgb(255_255_255/0.08)]"
                  : "border-white/10 bg-[#141414]",
              )}
              style={{ width: tile.size, height: tile.size } as CSSProperties}
            >
              {tile.icon}
            </div>
            <span
              className={cn(
                "absolute left-1/2 top-full mt-2 -translate-x-1/2 whitespace-nowrap",
                tile.main
                  ? "text-[13px] font-medium text-foreground/80"
                  : "text-[11px] text-subtle",
              )}
            >
              {tile.title}
            </span>
          </div>
        </div>
      ))}
    </div>
  );
}

/** FisKit's mark, glowing, with its name; the comets end and start here. */
export function HubIcon({ label }: { label: string }) {
  return (
    <div className="relative mx-auto grid h-28 w-28 place-items-center">
      <div
        className="absolute inset-[-34px] rounded-full border border-accent/15"
        aria-hidden
      />
      <div
        className="flow-spin absolute inset-[-16px] rounded-full border border-dashed border-accent/30"
        aria-hidden
      />
      <div
        className="absolute inset-0 rounded-[28%] bg-accent/60 blur-2xl"
        aria-hidden
      />
      <div
        data-beam-hub=""
        className="relative grid h-28 w-28 place-items-center rounded-[28%] border border-white/20 bg-gradient-to-br from-[#5aa4f3] to-[#1a4c97] shadow-[0_0_50px_rgb(57_135_229/0.5)]"
      >
        <Image
          src={iconLight}
          alt={label}
          width={64}
          height={64}
          className="h-16 w-16"
          priority
        />
      </div>
      <span className="absolute left-1/2 top-full mt-4 -translate-x-1/2 text-sm font-semibold tracking-tight">
        {label}
      </span>
    </div>
  );
}

/** What happens after issuing, in the order of the invoice's after texts. */
const AFTER_ICONS: LucideIcon[] = [Mail, RefreshCw, Search, LayoutDashboard];
/** Where each mini sheet sits around the invoice, and its tilt; they peek out from the sheet's edges. */
const AFTER_PLACES: { at: CSSProperties; tilt: number }[] = [
  { at: { top: "6%", left: "-30%" }, tilt: -6 },
  { at: { top: "38%", left: "-33%" }, tilt: 4 },
  { at: { bottom: "4%", left: "-20%" }, tilt: -3 },
  { at: { bottom: "-2%", right: "6%" }, tilt: 5 },
];

/** A deterministic QR-like pattern, so the drawing never changes between renders. */
function QrMark() {
  const size = 11;
  const cells: [number, number][] = [];
  for (let y = 0; y < size; y++) {
    for (let x = 0; x < size; x++) {
      const finder = (x < 3 && y < 3) || (x > 7 && y < 3) || (x < 3 && y > 7);
      if (
        finder
          ? !(x % 8 === 1 && y % 8 === 1)
          : (x * 7 + y * 13 + x * y) % 5 < 2
      )
        cells.push([x, y]);
    }
  }
  return (
    <svg viewBox={`0 0 ${size} ${size}`} className="h-full w-full" aria-hidden>
      {cells.map(([x, y]) => (
        <rect
          key={`${x}-${y}`}
          x={x}
          y={y}
          width={1}
          height={1}
          fill="#dbe7f7"
        />
      ))}
    </svg>
  );
}

/** A value that arrives with a comet: a grey bar until it lands, then the value fades in. */
function Filled({
  id,
  children,
  className,
}: {
  id: string;
  children: ReactNode;
  className?: string;
}) {
  return (
    <span data-beam-field="" className={cn("relative inline-grid", className)}>
      <span data-beam-node={id} className="field-value col-start-1 row-start-1">
        {children}
      </span>
      <span
        className="field-wait col-start-1 row-start-1 my-auto h-2.5 w-full rounded bg-white/[0.08]"
        aria-hidden
      />
    </span>
  );
}

/**
 * A paper invoice on a small stack. Each round a blank sheet comes in, the sale's data and then ARCA's
 * (number, CAE, QR and the stamp) fill it in one comet at a time, and the finished sheet flies off to the
 * way back reaches the stores, then it flies off to the side and a blank one comes up from the stack. Each round
 * is another voucher type. The canvas drives it through data-phase and the fields' data-filled.
 */
export function InvoiceBuild({
  labels,
  className,
}: {
  labels: FlowLabels;
  className?: string;
}) {
  const m = labels.invoice;
  const tree: [string, string, number][] = [
    ["arca", "number", 0],
    ["arca", "date", 1],
    ["arca", "customer", 2],
    ["arca", "total", 3],
    ["arca", "cae", 4],
    ["arca", "qr", 5],
    ["arca", "stamp", 6],
  ];
  const row =
    "flex items-baseline justify-between gap-4 border-b border-white/[0.07] py-2 text-[12.5px]";
  const label = "text-muted";
  return (
    <div
      className={cn(
        "relative mx-auto grid h-[540px] w-full max-w-[420px] place-items-center max-[1500px]:scale-[0.76]",
        className,
      )}
      data-beam-tree={JSON.stringify(tree)}
      aria-hidden
    >
      <div className="absolute inset-[8%] bg-[radial-gradient(closest-side,rgb(57_135_229/0.2),transparent)]" />
      {/* The stack: the next invoices, waiting behind; they follow the front one off, a little later */}
      {[
        {
          back: 2,
          tilt: "rotate-[8deg]",
          tone: "bg-[#14181f] opacity-70",
          float: "6s",
        },
        { back: 1, tilt: "rotate-[3deg]", tone: "bg-[#181d26]", float: "5.2s" },
      ].map(({ back, tilt, tone, float }) => (
        <div
          key={back}
          className={cn("invoice-back absolute", tilt)}
          data-back={back}
        >
          <div
            className={cn(
              "flow-float relative h-[400px] w-[310px] overflow-hidden rounded-xl border border-white/[0.08] p-5 shadow-[0_20px_50px_-20px_rgb(0_0_0/0.9)]",
              tone,
            )}
            style={{ animationDuration: float, animationDelay: `${-back}s` }}
          >
            <span className="absolute inset-x-0 top-0 h-1 bg-gradient-to-r from-accent/50 to-accent/10" />
            <p
              data-beam-backtype={back}
              className="text-base font-bold tracking-tight text-foreground/60"
            >
              {m.types[back % m.types.length]}
            </p>
            <p className="mt-0.5 text-[11px] text-muted/70">{m.issuer}</p>
            <span className="mt-4 block text-[12.5px] text-foreground/45">
              {[
                [m.number, "0001-00000127"],
                [m.date, "12/11/2026"],
                [m.customer, m.customerValue],
                [m.total, "$ 8.900,00"],
                ["CAE", "76451234567889"],
              ].map(([key, value]) => (
                <span
                  key={key}
                  className="flex justify-between gap-4 border-b border-white/[0.05] py-2"
                >
                  <span className="text-muted/60">{key}</span>
                  <span className="font-mono">{value}</span>
                </span>
              ))}
            </span>
            <span className="mt-4 flex items-end justify-between gap-3 opacity-50">
              <span className="block h-[72px] w-[72px] rounded bg-white/[0.04] p-1 ring-1 ring-white/10">
                <QrMark />
              </span>
              <span className="back-stamp block -rotate-6 rounded-md border-2 border-[#3fd13f]/70 px-2.5 py-1 text-[11px] font-bold uppercase tracking-wide text-[#57e057]">
                {m.stamp}
              </span>
            </span>
          </div>
        </div>
      ))}
      {/* What happens once it is issued: mini sheets popping up around the invoice, one after another */}
      {m.after.map((text, i) => {
        const Icon = AFTER_ICONS[i % AFTER_ICONS.length];
        const place = AFTER_PLACES[i % AFTER_PLACES.length];
        return (
          <div
            key={text}
            className={cn(
              "invoice-chip absolute z-10",
              i < 2 && "max-[1500px]:hidden",
            )}
            style={{ ...place.at, transitionDelay: `${i * 260}ms` }}
          >
            <div
              className="flow-float"
              style={{
                animationDelay: `${-i * 1.3}s`,
                animationDuration: `${4.6 + i * 0.5}s`,
              }}
            >
              <div
                className="relative flex h-[148px] w-[112px] flex-col overflow-hidden rounded-md border border-white/[0.12] bg-[#121722] px-2.5 pb-2.5 pt-3 shadow-[0_18px_40px_-14px_rgb(0_0_0/0.95)]"
                style={{ transform: `rotate(${place.tilt}deg)` }}
              >
                <span className="chip-stripe absolute inset-x-0 top-0 h-0.5" />
                <span className="chip-icon grid h-6 w-6 place-items-center rounded border">
                  <Icon
                    className="chip-glyph h-3 w-3"
                    strokeWidth={2}
                    aria-hidden
                  />
                </span>
                <p className="mt-2 text-[11px] font-medium leading-snug text-foreground/90">
                  {text}
                </p>
                <span className="mt-auto space-y-1.5">
                  {["w-full", "w-5/6", "w-2/3"].map((width) => (
                    <span
                      key={width}
                      className={`block h-px ${width} bg-white/[0.08]`}
                    />
                  ))}
                </span>
              </div>
            </div>
          </div>
        );
      })}
      {/* The sheet being written */}
      <div className="invoice-sheet relative w-[310px]">
        <div
          className="flow-float relative overflow-hidden rounded-xl border border-white/[0.12] bg-[#121722] p-5 text-foreground shadow-[0_30px_70px_-20px_rgb(0_0_0/0.95),0_0_40px_rgb(57_135_229/0.12)]"
          style={{ animationDuration: "5.6s" }}
        >
          <div className="flex items-start justify-between">
            <div>
              <span className="absolute inset-x-0 top-0 h-1 bg-gradient-to-r from-accent/80 via-[#7fb4f2] to-accent/30" />
              <p
                data-beam-doctype={JSON.stringify(m.types)}
                className="text-base font-bold tracking-tight"
              >
                {m.types[0]}
              </p>
              <p className="mt-0.5 text-[11px] text-muted">{m.issuer}</p>
            </div>
            <span
              data-beam-target=""
              title={labels.authorityDetail}
              className="rounded-md border border-accent/50 bg-[#0b0d12] px-2.5 py-1 text-xs font-semibold tracking-tight text-white shadow-[0_0_24px_rgb(57_135_229/0.45)]"
            >
              {labels.authority}
            </span>
          </div>
          <div className="mt-4">
            <div className={row}>
              <span className={label}>{m.number}</span>
              <Filled
                id="number"
                className="min-w-[110px] text-right font-mono"
              >
                0001-00000128
              </Filled>
            </div>
            <div className={row}>
              <span className={label}>{m.date}</span>
              <Filled id="date" className="min-w-[80px] text-right font-mono">
                12/11/2026
              </Filled>
            </div>
            <div className={row}>
              <span className={label}>{m.customer}</span>
              <Filled id="customer" className="min-w-[100px] text-right">
                {m.customerValue}
              </Filled>
            </div>
            <div className={row}>
              <span className={label}>{m.total}</span>
              <Filled
                id="total"
                className="min-w-[90px] text-right font-mono font-semibold"
              >
                $ 12.500,00
              </Filled>
            </div>
            <div className={row}>
              <span className={label}>CAE</span>
              <Filled id="cae" className="min-w-[130px] text-right font-mono">
                76451234567890
              </Filled>
            </div>
          </div>
          <div className="mt-4 flex items-end justify-between gap-3">
            <Filled id="qr" className="h-[72px] w-[72px]">
              <span className="block h-[72px] w-[72px] rounded bg-white/[0.04] p-1 ring-1 ring-white/10">
                <QrMark />
              </span>
            </Filled>
            <Filled id="stamp">
              <span className="block -rotate-6 rounded-md border-2 border-[#3fd13f]/80 shadow-[0_0_20px_rgb(12_163_12/0.25)] px-2.5 py-1 text-center text-[11px] font-bold uppercase leading-tight tracking-wide text-[#57e057]">
                {m.stamp}
              </span>
            </Filled>
          </div>
        </div>
      </div>
    </div>
  );
}


/** One loop of the phone scene, in seconds; every animation below shares it (see .mflow-* in globals.css). */
const CYCLE = 7;
/** The phone scene is drawn on a 340 px grid; the SVG paths use the same numbers. */
const W = 340;
const ROW = 44;
const ROWS_Y = [0, 1, 2, 3, 4].map((i) => ROW / 2 + ROW * i);
/** Where the lines leave the column of sources, and FisKit's centre. */
const PORT_X = 150;
const HUB = { x: 262, y: ROWS_Y[2], size: 64 };
/** Top of the invoice card. */
const CARD_Y = 238;
const DROP_FROM = HUB.y + HUB.size / 2 + 34;

/** A comet along a path: travels during [start, start + travel] of the cycle and is hidden the rest of it. */
function Comet({ path, start, travel, tone }: { path: string; start: number; travel: number; tone: "blue" | "green" }) {
  const end = travel / CYCLE;
  const colors = tone === "blue" ? { core: "#dbe8ff", halo: "#3987e5" } : { core: "#d6ffd6", halo: "#16b316" };
  return (
    <g opacity="0">
      <circle r="9" fill={colors.halo} opacity="0.35" />
      <circle r="3.2" fill={colors.core} />
      <animateMotion
        path={path}
        dur={`${CYCLE}s`}
        begin={`${start}s`}
        repeatCount="indefinite"
        keyPoints="0;1;1"
        keyTimes={`0;${end.toFixed(3)};1`}
        calcMode="spline"
        keySplines="0.45 0 0.55 1;0 0 1 1"
      />
      <animate
        attributeName="opacity"
        values="1;1;0;0"
        keyTimes={`0;${(end - 0.005).toFixed(3)};${end.toFixed(3)};1`}
        dur={`${CYCLE}s`}
        begin={`${start}s`}
        repeatCount="indefinite"
      />
    </g>
  );
}

const MOBILE_SOURCES: { key: keyof FlowLabels["sources"]; icon: ReactNode }[] = [
  { key: "tiendanube", icon: <Cloud className="h-4 w-4 text-[#8aa4ff]" aria-hidden /> },
  { key: "woocommerce", icon: <Mark icon={siWoocommerce} className="h-[78%] w-[78%]" /> },
  { key: "mercadopago", icon: <Mark icon={siMercadopago} className="h-[62%] w-[62%]" /> },
  { key: "api", icon: <Code2 className="h-4 w-4 text-[#9cc3f3]" aria-hidden /> },
  { key: "agent", icon: <Bot className="h-4 w-4 text-foreground" aria-hidden /> },
];

/**
 * Phones and tablets: the hero's story in one screen, animated. Where you sell is on the left and the sales
 * fly into FisKit on the right; FisKit sends them down to ARCA, the invoice below fills in and gets its stamp,
 * and the CAE goes back up in green. Pure SVG and CSS, no script; with reduced motion it shows the finished
 * invoice.
 */
export function MobileFlow({ labels, className }: { labels: FlowLabels; className?: string }) {
  const m = labels.invoice;
  const into = ROWS_Y.map((y) => `M ${PORT_X} ${y} C ${PORT_X + 50} ${y}, ${HUB.x - 70} ${HUB.y}, ${HUB.x - HUB.size / 2} ${HUB.y}`);
  const back = ROWS_Y.map((y) => `M ${HUB.x - HUB.size / 2} ${HUB.y} C ${HUB.x - 70} ${HUB.y}, ${PORT_X + 50} ${y}, ${PORT_X} ${y}`);
  const down = `M ${HUB.x} ${DROP_FROM} L ${HUB.x} ${CARD_Y}`;
  const up = `M ${HUB.x} ${CARD_Y} L ${HUB.x} ${DROP_FROM}`;
  const fields: [string, string][] = [
    [m.number, "0001-00000127"],
    [m.total, "$ 8.900,00"],
    ["CAE", "76451234567889"],
  ];
  // Timeline (seconds within the cycle): sources → FisKit, FisKit → ARCA, fields, stamp, CAE back
  const FILL = 2.2;
  const STEP = 0.35;
  const STAMP = FILL + fields.length * STEP + 0.1;
  return (
    <figure className={cn("mx-auto w-[340px] origin-top max-[371px]:scale-[0.9]", className)}>
      <figcaption className="sr-only">{labels.caption}</figcaption>
      <div className="relative" aria-hidden>
        {/* The lines and comets, under the tiles */}
        <svg viewBox={`0 0 ${W} ${CARD_Y}`} width={W} height={CARD_Y} className="absolute left-0 top-0 overflow-visible">
          {into.map((d) => (
            <path key={d} d={d} fill="none" stroke="rgb(57 135 229 / 0.2)" strokeWidth="1.2" strokeDasharray="3 4" />
          ))}
          {ROWS_Y.map((y) => (
            <circle key={y} cx={PORT_X} cy={y} r="2.5" fill="rgb(57 135 229 / 0.6)" />
          ))}
          <path d={down} fill="none" stroke="rgb(57 135 229 / 0.25)" strokeWidth="1.2" strokeDasharray="3 4" />
          <g className="motion-reduce:hidden">
            {into.map((d, i) => (
              <Comet key={`in${i}`} path={d} start={i * 0.12} travel={0.95} tone="blue" />
            ))}
            {[-1, 0, 1].map((n) => (
              <Comet
                key={`out${n}`}
                path={`M ${HUB.x} ${DROP_FROM} C ${HUB.x + n * 26} ${DROP_FROM + 25}, ${HUB.x + n * 16} ${CARD_Y - 25}, ${HUB.x} ${CARD_Y}`}
                start={1.55 + Math.abs(n) * 0.1}
                travel={0.6}
                tone="blue"
              />
            ))}
            <Comet path={up} start={STAMP + 0.1} travel={0.4} tone="green" />
            {back.map((d, i) => (
              <Comet key={`back${i}`} path={d} start={STAMP + 0.5 + i * 0.07} travel={0.75} tone="green" />
            ))}
          </g>
        </svg>

        {/* Where you sell */}
        <ul className="relative w-[150px]" style={{ height: CARD_Y - 18 }}>
          {MOBILE_SOURCES.map((source, i) => (
            <li key={source.key} className="flex items-center gap-2.5" style={{ height: ROW }}>
              <span
                className="mflow-tile grid h-9 w-9 shrink-0 place-items-center rounded-[26%] border border-white/15 bg-[#191919] shadow-[0_8px_20px_-8px_rgb(0_0_0/0.95),inset_0_1px_0_rgb(255_255_255/0.08)]"
                style={{ animationDelay: `${STAMP + 1.2 + i * 0.07}s` }}
              >
                {source.icon}
              </span>
              <span className="text-[12.5px] leading-tight text-foreground/80">{labels.sources[source.key]}</span>
            </li>
          ))}
        </ul>

        {/* FisKit */}
        <div className="absolute" style={{ left: HUB.x - HUB.size / 2, top: HUB.y - HUB.size / 2, width: HUB.size }}>
          <div className="relative grid h-16 w-16 place-items-center">
            <div className="flow-spin absolute inset-[-10px] rounded-full border border-dashed border-accent/30" />
            <div className="mflow-pulse absolute inset-0 rounded-[28%] bg-accent/60 blur-xl" style={{ animationDelay: "1.3s" }} />
            <div className="relative grid h-16 w-16 place-items-center rounded-[28%] border border-white/20 bg-gradient-to-br from-[#5aa4f3] to-[#1a4c97] shadow-[0_0_34px_rgb(57_135_229/0.45)]">
              <Image src={iconLight} alt="" width={40} height={40} className="h-10 w-10" />
            </div>
          </div>
          <p className="mt-2.5 text-center text-sm font-semibold tracking-tight">{labels.hub}</p>
        </div>

        {/* ARCA's invoice, filling in */}
        <div className="relative mt-[18px] overflow-hidden rounded-xl border border-white/[0.1] bg-[#181d26] px-4 pb-3 pt-4 shadow-[0_20px_50px_-20px_rgb(0_0_0/0.9)]">
          <span className="absolute inset-x-0 top-0 h-1 bg-gradient-to-r from-accent to-accent/20" />
          <div className="flex items-start justify-between gap-3">
            <div>
              <p className="text-[15px] font-bold tracking-tight">{m.types[0]}</p>
              <p className="mt-0.5 text-[10px] text-muted">{m.issuer}</p>
            </div>
            <span className="rounded border border-white/15 px-1.5 py-0.5 text-[10px] font-bold tracking-wide text-foreground/80">{labels.authority}</span>
          </div>
          <div className="mt-2 text-[12px]">
            {fields.map(([key, value], i) => (
              <div key={key} className="flex items-center justify-between gap-3 border-b border-white/[0.06] py-1.5">
                <span className="text-muted">{key}</span>
                <span className="relative">
                  {/* Empty bar until ARCA fills the field */}
                  <span className="mflow-bar absolute inset-y-0.5 right-0 w-28 rounded bg-white/[0.07] motion-reduce:hidden" style={{ animationDelay: `${FILL + i * STEP}s` }} />
                  <span className="mflow-value relative font-mono text-foreground/85 motion-reduce:opacity-100" style={{ animationDelay: `${FILL + i * STEP}s` }}>
                    {value}
                  </span>
                </span>
              </div>
            ))}
          </div>
          <div className="mt-2.5 flex items-center justify-between gap-3">
            <span className="min-w-0 text-[11px] leading-snug text-muted">
              {labels.customer} · {labels.customerDetail.charAt(0).toLowerCase() + labels.customerDetail.slice(1)}
            </span>
            <span
              className="mflow-stamp block shrink-0 whitespace-nowrap -rotate-6 rounded-md border-2 border-[#3fd13f]/70 px-2 py-0.5 text-[10px] font-bold uppercase tracking-wide text-[#57e057] motion-reduce:opacity-100"
              style={{ animationDelay: `${STAMP}s` }}
            >
              {m.stamp}
            </span>
          </div>
        </div>
      </div>
    </figure>
  );
}
