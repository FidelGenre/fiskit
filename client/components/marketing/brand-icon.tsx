import type { SimpleIcon } from "simple-icons";
import { cn } from "@/lib/utils";

/** A brand mark from Simple Icons; marks that are almost black are drawn white so they show on dark surfaces. */
export function BrandIcon({ icon, className }: { icon: SimpleIcon; className?: string }) {
  const dark = ["000000", "191919", "092E20"].includes(icon.hex.toUpperCase());
  return (
    <svg viewBox="0 0 24 24" className={cn("h-[50%] w-[50%]", className)} aria-hidden>
      <path d={icon.path} fill={dark ? "#ededed" : `#${icon.hex}`} />
    </svg>
  );
}
