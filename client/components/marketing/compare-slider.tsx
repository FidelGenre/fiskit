"use client";

import {
  useEffect,
  useRef,
  useState,
  type KeyboardEvent,
  type PointerEvent,
} from "react";
import { ChevronsLeftRight } from "lucide-react";

/** How close to each side the line goes, in percent, and how long a full back-and-forth takes. */
const EDGE = 0;
const PERIOD = 9000;

/**
 * Two versions of the same request on top of each other, split by a line that sweeps back and forth on its
 * own: ARCA's SOAP on the left, the FisKit call on the right. Grabbing the line (or using the arrow keys)
 * takes over and stops the sweep. With reduced motion it rests in the middle.
 */
export function CompareSlider({
  before,
  after,
  beforeLabel,
  afterLabel,
  label,
}: {
  before: string;
  after: string;
  beforeLabel: string;
  afterLabel: string;
  label: string;
}) {
  const [split, setSplit] = useState(50);
  const [held, setHeld] = useState(false);
  const box = useRef<HTMLDivElement>(null);
  const dragging = useRef(false);
  const current = useRef(50);
  const resume = useRef<number | undefined>(undefined);

  useEffect(() => {
    current.current = split;
  }, [split]);

  useEffect(() => {
    if (held || window.matchMedia("(prefers-reduced-motion: reduce)").matches)
      return;
    // Edge to edge, resting a moment at each end: the cosine overshoots and is clamped. It starts from
    // wherever the line is, so letting go never makes it jump.
    const SPAN = 0.62;
    const from = Math.min(
      1,
      Math.max(0, (current.current - EDGE) / (100 - 2 * EDGE)),
    );
    const offset =
      Math.acos(Math.min(1, Math.max(-1, (0.5 - from) / SPAN))) / (2 * Math.PI);
    let frame = 0;
    const start = performance.now();
    const tick = (now: number) => {
      const t = ((now - start) / PERIOD + offset) % 1;
      const wave = Math.min(
        1,
        Math.max(0, 0.5 - SPAN * Math.cos(t * 2 * Math.PI)),
      );
      setSplit(EDGE + wave * (100 - 2 * EDGE));
      frame = requestAnimationFrame(tick);
    };
    frame = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(frame);
  }, [held]);

  useEffect(() => () => window.clearTimeout(resume.current), []);

  /** Hands the line back to the sweep a little after the person lets go. */
  function letGo() {
    dragging.current = false;
    window.clearTimeout(resume.current);
    resume.current = window.setTimeout(() => setHeld(false), 2000);
  }

  function moveTo(clientX: number) {
    const rect = box.current?.getBoundingClientRect();
    if (!rect) return;
    setSplit(
      Math.min(
        100 - EDGE,
        Math.max(EDGE, ((clientX - rect.left) / rect.width) * 100),
      ),
    );
  }

  function onPointerDown(event: PointerEvent) {
    window.clearTimeout(resume.current);
    setHeld(true);
    dragging.current = true;
    event.currentTarget.setPointerCapture(event.pointerId);
    moveTo(event.clientX);
  }

  function onKeyDown(event: KeyboardEvent) {
    if (event.key !== "ArrowLeft" && event.key !== "ArrowRight") return;
    event.preventDefault();
    setHeld(true);
    setSplit((value) =>
      Math.min(
        100 - EDGE,
        Math.max(EDGE, value + (event.key === "ArrowLeft" ? -5 : 5)),
      ),
    );
    letGo();
  }

  // Same place and size on both sides, so the line shows the same spot before and after
  const pre =
    "overflow-hidden p-5 pt-12 font-mono text-[12px] leading-relaxed";
  return (
    <div
      ref={box}
      className="relative"
    >
      <div className="relative overflow-hidden rounded-lg border border-border bg-[#0c0c0c]">
        {/* Without FisKit: the whole SOAP envelope */}
        <pre className={`relative ${pre} text-subtle`} aria-label={beforeLabel}>
          <code>{before}</code>
        </pre>
        <span className="absolute left-4 top-3 rounded-full border border-border bg-surface px-2.5 py-0.5 text-[11px] text-muted">
          {beforeLabel}
        </span>

        {/* With FisKit: the same thing, revealed from the line to the right */}
        <div
          className="absolute inset-0 bg-[linear-gradient(180deg,#0f1a2b,#0d1117)]"
          style={{ clipPath: `inset(0 0 0 ${split}%)` }}
        >
          <pre className={`absolute inset-0 ${pre} text-[#cfe1fa]`} aria-label={afterLabel}>
            <code>{after}</code>
          </pre>
          <span className="absolute right-4 top-3 rounded-full border border-accent/40 bg-accent/10 px-2.5 py-0.5 text-[11px] text-[#8fbaf0]">
            {afterLabel}
          </span>
        </div>
      </div>

      {/*
        The line and its handle: outside the clipped layer, so it can reach both edges. Only the line is
        dragged, so the code on either side scrolls normally with the wheel or a finger.
      */}
      <div
        className="absolute inset-y-0 w-5 -translate-x-1/2 cursor-ew-resize touch-none select-none"
        style={{ left: `${split}%` }}
        onPointerDown={onPointerDown}
        onPointerMove={(event) => dragging.current && moveTo(event.clientX)}
        onPointerUp={letGo}
        onPointerCancel={letGo}
      >
        <span
          className="absolute inset-y-0 left-1/2 w-px bg-accent shadow-[0_0_14px_rgb(57_135_229/0.8)]"
          aria-hidden
        />
        <button
          type="button"
          role="slider"
          aria-label={label}
          aria-valuemin={0}
          aria-valuemax={100}
          aria-valuenow={Math.round(split)}
          onKeyDown={onKeyDown}
          className="absolute left-1/2 top-1/2 grid h-9 w-9 -translate-x-1/2 -translate-y-1/2 cursor-ew-resize place-items-center rounded-full border border-accent/60 bg-background text-[#8fbaf0] shadow-[0_0_20px_rgb(57_135_229/0.5)] focus-visible:outline focus-visible:outline-2 focus-visible:outline-accent"
        >
          <ChevronsLeftRight className="h-4 w-4" aria-hidden />
        </button>
      </div>
    </div>
  );
}
