import { cn } from "@/lib/utils";
import type { ButtonHTMLAttributes } from "react";

type Variante = "primary" | "secondary" | "ghost" | "danger";
type Tamanio = "sm" | "md" | "icon";

const variantes: Record<Variante, string> = {
  primary:
    "bg-foreground text-background hover:bg-foreground/90 shadow-[0_0_0_1px_rgb(255_255_255/0.08),0_1px_2px_rgb(0_0_0/0.4)]",
  secondary: "bg-surface-raised text-foreground border border-border hover:border-border-strong hover:bg-[#1c1c1c]",
  ghost: "text-muted hover:text-foreground hover:bg-surface-raised",
  danger: "text-critical border border-border hover:border-critical/60 hover:bg-critical/10",
};

const tamanios: Record<Tamanio, string> = {
  sm: "h-8 px-3 text-[13px] gap-1.5",
  md: "h-9 px-4 text-sm gap-2",
  icon: "h-8 w-8 justify-center",
};

export function Button({
  className,
  variant = "primary",
  size = "md",
  ...props
}: ButtonHTMLAttributes<HTMLButtonElement> & { variant?: Variante; size?: Tamanio }) {
  return (
    <button
      className={cn(
        "inline-flex items-center rounded-md font-medium transition-all duration-150 active:scale-[0.98]",
        "focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent/60 focus-visible:ring-offset-2 focus-visible:ring-offset-background",
        "disabled:pointer-events-none disabled:opacity-50",
        variantes[variant],
        tamanios[size],
        className,
      )}
      {...props}
    />
  );
}
