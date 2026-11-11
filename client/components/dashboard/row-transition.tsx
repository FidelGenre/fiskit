"use client";

import { ViewTransition, type ReactNode } from "react";

/**
 * A table row that fades in when it first appears and slides when the rows above it change, using the
 * browser's View Transitions (browsers without them just show the change).
 */
export function RowTransition({ children }: { children: ReactNode }) {
  return (
    <ViewTransition enter="row-enter" update="row-move" exit="none" default="none">
      {children}
    </ViewTransition>
  );
}
