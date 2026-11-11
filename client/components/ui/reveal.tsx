import { Suspense, type ReactNode } from "react";

/**
 * Suspense whose content fades in when it arrives, instead of popping in. Later refreshes of the same
 * content do not animate again: only what is newly mounted does.
 */
export function Reveal({ fallback, children, className }: { fallback: ReactNode; children: ReactNode; className?: string }) {
  return (
    <div className={className ? `reveal ${className}` : "reveal"}>
      <Suspense fallback={fallback}>{children}</Suspense>
    </div>
  );
}
