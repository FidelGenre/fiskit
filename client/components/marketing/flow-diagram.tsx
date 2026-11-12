import Image from "next/image";
import { ArrowDown } from "lucide-react";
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
};

const SOURCES = [
  { key: "tiendanube", badge: "TN", color: "#2c3357", text: "#fff" },
  { key: "woocommerce", badge: "Woo", color: "#7f54b3", text: "#fff" },
  { key: "mercadopago", badge: "MP", color: "#00b1ea", text: "#fff" },
  { key: "api", badge: "{ }", color: "#232323", text: "#ededed" },
  { key: "agent", badge: "AI", color: "#ededed", text: "#0a0a0a" },
] as const;

/** Vertical centre of each source chip in the desktop drawing. */
const ROWS = [56, 138, 220, 302, 384];
const HUB = { x: 520, y: 220 };

/**
 * How FisKit works, drawn: wherever the company sells sends the sale, FisKit gets the CAE from ARCA and the
 * customer receives the PDF. Dots travel along the lines; with reduced motion the drawing stands still.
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
  const sourcePaths = ROWS.map((y) => `M232 ${y} C 350 ${y}, 360 ${HUB.y}, ${HUB.x - 84} ${HUB.y}`);
  const toAuthority = `M${HUB.x + 84} ${HUB.y - 18} C 690 ${HUB.y - 18}, 690 125, 784 125`;
  const toCustomer = `M${HUB.x + 84} ${HUB.y + 18} C 690 ${HUB.y + 18}, 690 315, 784 315`;
  return (
    <svg viewBox="0 0 1000 440" className="hidden w-full md:block" aria-hidden>
      <defs>
        <radialGradient id="hub-glow">
          <stop offset="0%" stopColor="rgb(57 135 229 / 0.35)" />
          <stop offset="100%" stopColor="rgb(57 135 229 / 0)" />
        </radialGradient>
      </defs>

      {/* Lines, then the dots travelling on them */}
      {sourcePaths.map((d) => (
        <path key={d} d={d} fill="none" stroke="var(--border-strong)" strokeWidth="1.5" />
      ))}
      <path d={toAuthority} fill="none" stroke="var(--border-strong)" strokeWidth="1.5" />
      <path d={toCustomer} fill="none" stroke="var(--border-strong)" strokeWidth="1.5" />
      <g className="flow-dot">
        {sourcePaths.map((d, i) => (
          <circle key={d} r="3.5" fill="var(--accent)">
            <animateMotion dur="2.6s" begin={`${i * 0.45}s`} repeatCount="indefinite" path={d} />
          </circle>
        ))}
        <circle r="3.5" fill="var(--good)">
          <animateMotion dur="1.8s" begin="1.1s" repeatCount="indefinite" path={toAuthority} />
        </circle>
        <circle r="3.5" fill="var(--good)">
          <animateMotion dur="1.8s" begin="1.6s" repeatCount="indefinite" path={toCustomer} />
        </circle>
      </g>

      {/* Where the company sells */}
      {SOURCES.map((source, i) => (
        <g key={source.key} transform={`translate(20 ${ROWS[i] - 24})`}>
          <rect width="212" height="48" rx="24" fill="var(--surface)" stroke="var(--border)" />
          <circle cx="24" cy="24" r="16" fill={source.color} stroke="var(--border)" />
          <text x="24" y="28" textAnchor="middle" fontSize="10" fontWeight="700" fill={source.text}>
            {source.badge}
          </text>
          <text x="50" y="29" fontSize="14" fill="var(--foreground)">
            {labels.sources[source.key]}
          </text>
        </g>
      ))}

      {/* FisKit */}
      <circle cx={HUB.x} cy={HUB.y} r="150" fill="url(#hub-glow)" />
      <circle cx={HUB.x} cy={HUB.y} r="98" fill="none" stroke="var(--border)" strokeDasharray="3 7" className="flow-spin" />
      <circle cx={HUB.x} cy={HUB.y} r="84" fill="var(--surface)" stroke="var(--border-strong)" />
      <foreignObject x={HUB.x - 30} y={HUB.y - 46} width="60" height="60">
        <Image src={iconLight} alt="" width={60} height={60} className="h-[60px] w-[60px]" />
      </foreignObject>
      <text x={HUB.x} y={HUB.y + 38} textAnchor="middle" fontSize="18" fontWeight="600" fill="var(--foreground)">
        {labels.hub}
      </text>
      <text x={HUB.x} y={HUB.y + 132} textAnchor="middle" fontSize="12.5" fill="var(--muted)">
        {labels.hubDetail}
      </text>

      {/* ARCA and the customer */}
      <Node x={784} y={70} title={labels.authority} detail={labels.authorityDetail} />
      <Node x={784} y={260} title={labels.customer} detail={labels.customerDetail} />
      <Tag x={690} y={150} text={labels.cae} />
      <Tag x={690} y={290} text={labels.pdf} />
    </svg>
  );
}

function Node({ x, y, title, detail }: { x: number; y: number; title: string; detail: string }) {
  return (
    <g transform={`translate(${x} ${y})`}>
      <rect width="196" height="110" rx="16" fill="var(--surface)" stroke="var(--border-strong)" />
      <text x="98" y="52" textAnchor="middle" fontSize="22" fontWeight="600" fill="var(--foreground)">
        {title}
      </text>
      <text x="98" y="78" textAnchor="middle" fontSize="12.5" fill="var(--muted)">
        {detail}
      </text>
    </g>
  );
}

function Tag({ x, y, text }: { x: number; y: number; text: string }) {
  const width = text.length * 7.5 + 22;
  return (
    <g transform={`translate(${x - width / 2} ${y - 12})`}>
      <rect width={width} height="24" rx="12" fill="var(--background)" stroke="rgb(12 163 12 / 0.45)" />
      <text x={width / 2} y="16" textAnchor="middle" fontSize="11.5" fontFamily="var(--font-geist-mono)" fill="var(--foreground)">
        {text}
      </text>
    </g>
  );
}

/** On phones the same story reads top to bottom. */
function Mobile({ labels }: { labels: Labels }) {
  const card = "rounded-xl border border-border bg-surface px-4 py-3 text-center";
  return (
    <div className="flex flex-col items-center gap-3 md:hidden" aria-hidden>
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
      <div className={cn(card, "flex w-full max-w-xs flex-col items-center gap-2 border-border-strong py-4")}>
        <Image src={iconLight} alt="" width={40} height={40} className="h-10 w-10" />
        <p className="text-base font-semibold">{labels.hub}</p>
        <p className="text-xs text-muted">{labels.hubDetail}</p>
      </div>
      <ArrowDown className="flow-bounce h-5 w-5 text-good" />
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
