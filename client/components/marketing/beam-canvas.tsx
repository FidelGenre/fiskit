"use client";

import { useEffect, useRef } from "react";

type Point = { x: number; y: number };
type Curve = { p0: Point; p1: Point; p2: Point; p3: Point };
/** A comet: flies along its curve between start and start + duration (ms within the cycle). */
type Comet = Curve & { start: number; duration: number };
type Spot = Point & { w: number; h: number };
type Tone = "blue" | "green";
/** Tail colour, head colour and halo colour of each tone: blue goes to ARCA, green comes back authorized. */
const TONES: Record<Tone, { tail: [number, number, number]; head: [number, number, number]; halo: [number, number, number] }> = {
  blue: { tail: [57, 135, 229], head: [217, 230, 255], halo: [110, 170, 250] },
  green: { tail: [12, 163, 12], head: [205, 255, 205], halo: [90, 220, 110] },
};

const IN_DURATION = 2100;
const IN_STAGGER = 230;
const OUT_DURATION = 2000;
const OUT_COUNT = 5;
const HOP_DURATION = 700;
const HOP_GAP = 400;
const BACK_DURATION = 1000;
const HOME_DURATION = 1200;
const PAUSE = 2300;
const CRUMPLE = 1950;
const TRAIL = 0.17;
const SAMPLES = 20;

function bezier(c: Curve, t: number): Point {
  const u = 1 - t;
  const a = u * u * u;
  const b = 3 * u * u * t;
  const d = 3 * u * t * t;
  const e = t * t * t;
  return { x: a * c.p0.x + b * c.p1.x + d * c.p2.x + e * c.p3.x, y: a * c.p0.y + b * c.p1.y + d * c.p2.y + e * c.p3.y };
}

const easeInOut = (t: number) => (t < 0.5 ? 2 * t * t : 1 - (-2 * t + 2) ** 2 / 2);
const easeOut = (t: number) => 1 - (1 - t) ** 3;
const SPIN = 1000;

function resetTile(el: HTMLElement) {
  el.style.borderColor = "";
  el.style.boxShadow = "";
}

/** Rises and falls smoothly over [0, 1]. */
const swell = (t: number) => (t <= 0 || t >= 1 ? 0 : Math.sin(Math.PI * t));

/**
 * The hero animation, on a canvas at the screen's frame rate. Every [data-beam-source] sends a comet out of
 * its tile; as they land FisKit ([data-beam-hub]) slowly charges, releases a soft wave and sends them on to
 * ARCA ([data-beam-target]), which fills in the invoice's fields ([data-beam-node]) one after another. Then the way back, in green:
 * ARCA returns the CAE to FisKit, which hands it to every source. Positions come from the page, so it follows
 * the layout. It pauses off screen, in a hidden tab and with reduced motion.
 */
export function BeamCanvas() {
  const canvasRef = useRef<HTMLCanvasElement>(null);

  useEffect(() => {
    const canvas = canvasRef.current;
    const scene = canvas?.parentElement;
    const context = canvas?.getContext("2d");
    if (!canvas || !scene || !context) return;
    if (window.matchMedia("(prefers-reduced-motion: reduce)").matches) return;
    const ctx = context;

    let incoming: Comet[] = [];
    let launchers: { el: HTMLElement; spot: Spot; start: number }[] = [];
    let outgoing: Comet[] = [];
    let orbiting: (Comet & { spot: Spot; el: Element; fromEl: Element })[] = [];
    let backward: Comet[] = [];
    let homeward: Comet[] = [];
    let backAt = 0;
    let crumpleAt = 0;
    let doneAt = 0;
    let sheets = 0;
    let sheet: HTMLElement | null = null;
    let cycle = 9000;
    let hub: Spot | null = null;
    let hubEl: HTMLElement | null = null;
    let target: Spot | null = null;
    let burstAt = 0;
    let arriveAt = 0;
    let frame = 0;
    let visible = true;
    let origin = 0;

    function at(el: Element): Spot {
      const box = el.getBoundingClientRect();
      const base = scene!.getBoundingClientRect();
      return { x: box.left + box.width / 2 - base.left, y: box.top + box.height / 2 - base.top, w: box.width, h: box.height };
    }

    function layout() {
      const ratio = window.devicePixelRatio || 1;
      const { width, height } = scene!.getBoundingClientRect();
      canvas!.width = Math.round(width * ratio);
      canvas!.height = Math.round(height * ratio);
      canvas!.style.width = `${width}px`;
      canvas!.style.height = `${height}px`;
      ctx.setTransform(ratio, 0, 0, ratio, 0, 0);

      incoming = [];
      for (const l of launchers) resetTile(l.el);
      launchers = [];
      outgoing = [];
      orbiting = [];
      backward = [];
      homeward = [];
      hub = null;
      target = null;
      hubEl = scene!.querySelector<HTMLElement>("[data-beam-hub]");
      if (!hubEl || canvas!.offsetParent === null) return;
      hubEl.style.transform = "";
      const h = at(hubEl);
      hub = h;
      // Each comet starts at the centre of its tile, hidden behind it, so it is seen coming out of the tile
      [...scene!.querySelectorAll<HTMLElement>("[data-beam-source]")].forEach((el, i) => {
        const s = at(el);
        launchers.push({ el, spot: s, start: i * IN_STAGGER });
        const span = h.x - s.x;
        incoming.push({
          p0: { x: s.x, y: s.y },
          p1: { x: s.x + span * 0.32, y: s.y },
          p2: { x: s.x + span * 0.3, y: h.y + (s.y - h.y) * 0.05 },
          p3: { x: h.x, y: h.y },
          start: i * IN_STAGGER,
          duration: IN_DURATION,
        });
      });
      burstAt = Math.max(0, ...incoming.map((c) => c.start + c.duration)) + 250;

      const targetEl = scene!.querySelector("[data-beam-target]");
      if (!targetEl) return;
      const t = at(targetEl);
      target = t;
      for (let i = 0; i < OUT_COUNT; i++) {
        const spread = (i - (OUT_COUNT - 1) / 2) / ((OUT_COUNT - 1) / 2); // -1..1
        // A fan aimed at the middle of the sheet, every comet on its own line
        const sheetEl = scene!.querySelector(".invoice-sheet");
        const page = sheetEl ? at(sheetEl) : t;
        const end = { x: page.x - page.w * 0.12, y: page.y + spread * page.h * 0.3 };
        const reach = end.x - h.x;
        outgoing.push({
          p0: { x: h.x, y: h.y },
          p1: { x: h.x + reach * 0.3, y: h.y + spread * 150 },
          p2: { x: end.x - reach * 0.35, y: end.y + spread * 40 },
          p3: end,
          start: burstAt + Math.abs(spread) * 140,
          duration: OUT_DURATION,
        });
      }
      arriveAt = Math.max(...outgoing.map((c) => c.start + c.duration));
      // The pulse spreads through ARCA's chain hop by hop, in the order the page gives
      const treeEl = scene!.querySelector<HTMLElement>("[data-beam-tree]");
      const tree: [string, string, number][] = treeEl ? JSON.parse(treeEl.dataset.beamTree ?? "[]") : [];
      const node = (id: string) => (id === "arca" ? targetEl : scene!.querySelector(`[data-beam-node="${id}"]`));
      tree.forEach(([from, to, hop], i) => {
        const fromEl = node(from);
        const el = node(to);
        if (!fromEl || !el) return;
        const o = at(el);
        orbiting.push({
          ...toOrbit(at(fromEl), o),
          start: arriveAt + 100 + hop * HOP_GAP + (i % 4) * 40,
          duration: HOP_DURATION,
          spot: o,
          el,
          fromEl,
        });
      });

      // The way back: ARCA returns the CAE to FisKit, which hands it to every source
      const orbitDone = Math.max(arriveAt, ...orbiting.map((c) => c.start + c.duration));
      doneAt = orbitDone + 250;
      sheet = treeEl;
      [-1, 0, 1].forEach((spread, i) => {
        const span = h.x - t.x;
        backward.push({
          p0: { x: t.x, y: t.y },
          p1: { x: t.x + span * 0.35, y: t.y + spread * t.h * 0.3 + 40 },
          p2: { x: h.x - span * 0.35, y: h.y + spread * 30 + 50 },
          p3: { x: h.x, y: h.y },
          start: orbitDone - 200 + i * 90,
          duration: BACK_DURATION,
        });
      });
      backAt = Math.max(...backward.map((c) => c.start + c.duration));
      launchers.forEach((l, i) => {
        const span = l.spot.x - h.x;
        homeward.push({
          p0: { x: h.x, y: h.y },
          p1: { x: h.x + span * 0.3, y: h.y + 40 },
          p2: { x: l.spot.x - span * 0.3, y: l.spot.y + 30 },
          p3: { x: l.spot.x, y: l.spot.y },
          start: backAt + 120 + i * 70,
          duration: HOME_DURATION,
        });
      });
      crumpleAt = Math.max(...homeward.map((c) => c.start + c.duration)) + 150;
      cycle = crumpleAt + PAUSE;
    }

    /** From one block to the next, straight along the link. */
    function toOrbit(t: Point, o: Point): Curve {
      const mid = { x: (t.x + o.x) / 2, y: (t.y + o.y) / 2 };
      const bend = { x: 0, y: 0 }; // straight along the network's link
      return {
        p0: { x: t.x, y: t.y },
        p1: { x: mid.x + bend.x, y: mid.y + bend.y },
        p2: { x: mid.x + bend.x * 0.5, y: mid.y + bend.y * 0.5 },
        p3: { x: o.x, y: o.y },
      };
    }

    function drawComet(c: Comet, now: number, ease: (t: number) => number, width = 1, tone: Tone = "blue") {
      const colours = TONES[tone];
      const raw = (now - c.start) / c.duration;
      if (raw <= 0 || raw >= 1.1) return;
      const head = ease(Math.min(raw, 1));
      const fade = Math.min(1, raw / 0.15) * (raw > 0.85 ? Math.max(0, (1.1 - raw) / 0.25) : 1);
      let previous = bezier(c, Math.max(0, head - TRAIL));
      for (let s = 1; s <= SAMPLES; s++) {
        const point = bezier(c, Math.max(0, head - TRAIL + (TRAIL * s) / SAMPLES));
        const k = s / SAMPLES;
        const [r, g, b] = colours.tail.map((v, n) => Math.round(v + (colours.head[n] - v) * k));
        ctx.strokeStyle = `rgba(${r}, ${g}, ${b}, ${0.75 * fade * k * k})`;
        ctx.lineWidth = (0.5 + 1.8 * k) * width;
        ctx.beginPath();
        ctx.moveTo(previous.x, previous.y);
        ctx.lineTo(point.x, point.y);
        ctx.stroke();
        previous = point;
      }
      glow(previous, 9 * width, 0.35 * fade, tone);
      ctx.fillStyle = `rgba(${colours.head.join(", ")}, ${0.85 * fade})`;
      ctx.beginPath();
      ctx.arc(previous.x, previous.y, 1.5 * width, 0, Math.PI * 2);
      ctx.fill();
    }

    function glow(p: Point, radius: number, alpha: number, tone: Tone = "blue") {
      if (alpha <= 0.01 || radius <= 0) return;
      const { halo, tail } = TONES[tone];
      const g = ctx.createRadialGradient(p.x, p.y, 0, p.x, p.y, radius);
      g.addColorStop(0, `rgba(${halo.join(", ")}, ${alpha})`);
      g.addColorStop(0.5, `rgba(${tail.join(", ")}, ${alpha * 0.4})`);
      g.addColorStop(1, `rgba(${tail.join(", ")}, 0)`);
      ctx.fillStyle = g;
      ctx.beginPath();
      ctx.arc(p.x, p.y, radius, 0, Math.PI * 2);
      ctx.fill();
    }

    /**
     * FisKit trembles while it charges, harder as more comets land, then pops once when it releases and
     * stays still until the next round.
     */
    function shake(now: number, charging: number, after: number) {
      if (!hubEl) return;
      let x = 0;
      let y = 0;
      let turn = 0;
      let scale = 1;
      if (after < 0 && charging > 0) {
        const amp = 5.5 * charging * charging;
        x = amp * (Math.sin(now * 0.11) + 0.5 * Math.sin(now * 0.23));
        y = amp * 0.5 * Math.sin(now * 0.16 + 1.3);
        turn = 3.5 * charging * charging * Math.sin(now * 0.097 + 0.4);
      } else if (after >= 0 && after < SPIN) {
        // A push towards ARCA, settling back like a spring
        const t = after / SPIN;
        const spring = Math.exp(-3.5 * t) * Math.sin(2 * Math.PI * 1.2 * t);
        x = 7 * spring;
        turn = 10 * spring;
        scale = 1 + 0.04 * swell(t);
      }
      hubEl.style.transform = `translate(${x.toFixed(2)}px, ${y.toFixed(2)}px) rotate(${turn.toFixed(2)}deg) scale(${scale.toFixed(3)})`;
    }

    function lightTile(el: HTMLElement, k: number, tone: Tone = "blue") {
      const [r, g, b] = TONES[tone].tail;
      const [hr, hg, hb] = TONES[tone].halo;
      if (k <= 0.01) {
        if (el.style.boxShadow) resetTile(el);
        return;
      }
      el.style.borderColor = `rgba(${hr}, ${hg}, ${hb}, ${(0.15 + 0.55 * k).toFixed(3)})`;
      el.style.boxShadow = `0 0 ${(28 * k).toFixed(1)}px rgba(${r}, ${g}, ${b}, ${(0.55 * k).toFixed(3)}), inset 0 0 ${(14 * k).toFixed(1)}px rgba(${r}, ${g}, ${b}, ${(0.35 * k).toFixed(3)})`;
    }

    function draw(time: number) {
      frame = requestAnimationFrame(draw);
      if (!visible || document.hidden) return;
      if (!origin) origin = time;
      const now = (time - origin) % cycle;
      ctx.clearRect(0, 0, canvas!.width, canvas!.height);
      ctx.lineCap = "round";

      if (hub) {
        // Charge: builds up gently while the comets land, then eases away after the wave
        const first = incoming.length ? incoming[0].start + incoming[0].duration * 0.5 : 0;
        const charging = Math.min(1, Math.max(0, (now - first) / Math.max(1, burstAt - first)));
        const after = now - burstAt;
        shake(now, charging, after);
        const level = after < 0 ? 0.32 * easeInOut(charging) : 0.32 * Math.max(0, 1 - after / 1600);
        glow(hub, hub.w * (0.95 + 0.35 * charging), level);
        // A short green glow when the CAE comes back
        glow(hub, hub.w * 1.05, 0.3 * swell((now - backAt + 200) / 900), "green");
      }
      if (target) {
        // ARCA lights up slowly as the volley lands
        glow(target, target.w * 0.85, 0.3 * swell((now - arriveAt + 500) / 2400));
      }
      if (sheet) {
        // The first sheet comes in once; after each round the finished one crumples and a blank one follows
        const first = time - origin < cycle;
        const phase =
          now < crumpleAt
            ? first && now < 120
              ? "in"
              : now < doneAt
                ? "fill"
                : "done"
            : now < crumpleAt + CRUMPLE
              ? "crumple"
              : now < crumpleAt + CRUMPLE + 120
                ? "in"
                : "fill";
        if (sheet.dataset.phase !== phase) {
          sheet.dataset.phase = phase;
          // A new sheet is another kind of voucher
          const title = sheet.querySelector<HTMLElement>("[data-beam-doctype]");
          if (phase === "in" && title) {
            const types: string[] = JSON.parse(title.dataset.beamDoctype ?? "[]");
            if (types.length) {
              title.textContent = types[sheets % types.length];
              // The ones waiting behind are the next kinds
              sheet.querySelectorAll<HTMLElement>("[data-beam-backtype]").forEach((back) => {
                back.textContent = types[(sheets + Number(back.dataset.beamBacktype)) % types.length];
              });
              sheets++;
            }
          }
        }
      }
      let filledCount = 0;
      for (const c of orbiting) {
        const field = c.el.closest<HTMLElement>("[data-beam-field]");
        const filled = String(now >= c.start + c.duration * 0.9 && now < crumpleAt + CRUMPLE);
        if (field && field.dataset.filled !== filled) field.dataset.filled = filled;
        if (filled === "true") filledCount++;
        if (now > c.start - 50 && now < c.start + c.duration + 1300) {
          c.spot = at(c.el);
          Object.assign(c, toOrbit(at(c.fromEl), c.spot));
        }
        glow(c.spot, c.spot.w * 1.1, 0.4 * swell((now - c.start - c.duration + 150) / 1100));
      }

      if (sheet && orbiting.length) {
        const backs = String(filledCount >= 4 ? 2 : filledCount >= 2 ? 1 : 0);
        const stamped = String(filledCount >= orbiting.length);
        if (sheet.dataset.backs !== backs) sheet.dataset.backs = backs;
        if (sheet.dataset.stamped !== stamped) sheet.dataset.stamped = stamped;
        const arrived = String(now >= arriveAt - 200 && now < crumpleAt);
        if (sheet.dataset.arrived !== arrived) sheet.dataset.arrived = arrived;
      }
      launchers.forEach((l, i) => {
        const fire = swell((now - l.start + 250) / 1100);
        const home = homeward[i];
        const done = home ? swell((now - home.start - home.duration + 150) / 1300) : 0;
        glow(l.spot, l.spot.w * 1.05, 0.45 * fire);
        glow(l.spot, l.spot.w * 1.05, 0.4 * done, "green");
        if (done > fire) lightTile(l.el, done, "green");
        else lightTile(l.el, fire);
      });
      for (const c of incoming) drawComet(c, now, easeInOut);
      for (const c of outgoing) drawComet(c, now, easeInOut);
      for (const c of orbiting) drawComet(c, now, easeOut, 0.8);
      for (const c of backward) drawComet(c, now, easeInOut, 0.85, "green");
      for (const c of homeward) drawComet(c, now, easeOut, 0.85, "green");
    }

    layout();
    const resize = new ResizeObserver(layout);
    resize.observe(scene);
    const seen = new IntersectionObserver(([entry]) => {
      visible = entry.isIntersecting;
    });
    seen.observe(scene);
    const settle = window.setTimeout(layout, 1200);
    frame = requestAnimationFrame(draw);
    return () => {
      cancelAnimationFrame(frame);
      if (hubEl) hubEl.style.transform = "";
      for (const l of launchers) resetTile(l.el);
      for (const c of orbiting) delete c.el.closest<HTMLElement>("[data-beam-field]")?.dataset.filled;
      if (sheet) {
        delete sheet.dataset.phase;
        delete sheet.dataset.backs;
        delete sheet.dataset.stamped;
        delete sheet.dataset.arrived;
      }
      window.clearTimeout(settle);
      resize.disconnect();
      seen.disconnect();
    };
  }, []);

  return <canvas ref={canvasRef} className="pointer-events-none absolute inset-0 -z-[1] hidden lg:block" aria-hidden />;
}
