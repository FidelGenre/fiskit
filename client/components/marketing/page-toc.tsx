"use client";

import { useEffect, useState } from "react";
import { cn } from "@/lib/utils";

/** How far below the top of the window a section must start to count as the one being read (header + margin). */
const OFFSET = 120;

/**
 * "On this page" index that marks, while scrolling, the section being read: the last one whose title has
 * passed the top of the window. At the very bottom it marks the last one, even if it is short.
 */
export function PageToc({
  groups,
  label,
}: {
  groups: readonly { label: string; items: readonly (readonly [string, string])[] }[];
  label: string;
}) {
  const [active, setActive] = useState<string | null>(null);
  const items = groups.flatMap((group) => group.items);

  useEffect(() => {
    let frame = 0;
    const update = () => {
      frame = 0;
      let current: string | null = null;
      for (const [id] of items) {
        const section = document.getElementById(id);
        if (section && section.getBoundingClientRect().top - OFFSET <= 0) current = id;
      }
      const atBottom = window.innerHeight + window.scrollY >= document.documentElement.scrollHeight - 4;
      setActive(atBottom ? items[items.length - 1][0] : (current ?? items[0][0]));
    };
    const onScroll = () => {
      if (!frame) frame = requestAnimationFrame(update);
    };
    update();
    window.addEventListener("scroll", onScroll, { passive: true });
    window.addEventListener("resize", onScroll);
    return () => {
      window.removeEventListener("scroll", onScroll);
      window.removeEventListener("resize", onScroll);
      if (frame) cancelAnimationFrame(frame);
    };
    // groups is static for the page: the ids never change while it is open
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  return (
    <div className="sticky top-24 max-h-[calc(100vh-7rem)] overflow-y-auto pb-6">
      <p className="text-xs font-medium uppercase tracking-wider text-subtle">{label}</p>
      {groups.map((group) => (
        <div key={group.label} className="mt-4">
          <p className="pb-1.5 text-[13px] font-medium text-foreground">{group.label}</p>
          <ul className="flex flex-col gap-0.5 border-l border-border text-sm">
            {group.items.map(([id, title]) => {
              const isActive = active === id;
              return (
                <li key={id}>
                  <a
                    href={`#${id}`}
                    aria-current={isActive ? "location" : undefined}
                    className={cn(
                      "-ml-px block border-l py-1 pl-3 transition-colors",
                      isActive ? "border-foreground font-medium text-foreground" : "border-transparent text-muted hover:text-foreground",
                    )}
                  >
                    {title}
                  </a>
                </li>
              );
            })}
          </ul>
        </div>
      ))}
    </div>
  );
}
