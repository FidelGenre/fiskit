import { NOMBRE_PRODUCTO } from "@/lib/marca";

export function Logo() {
  return (
    <div className="flex items-center gap-2.5">
      <div className="grid h-7 w-7 place-items-center rounded-md bg-foreground text-background">
        <svg viewBox="0 0 24 24" className="h-4 w-4" fill="none" stroke="currentColor" strokeWidth={2.4} aria-hidden>
          <path d="M4 18 12 5l8 13M7.5 13h9" strokeLinecap="round" strokeLinejoin="round" />
        </svg>
      </div>
      <span className="text-sm font-semibold tracking-tight">{NOMBRE_PRODUCTO}</span>
    </div>
  );
}
