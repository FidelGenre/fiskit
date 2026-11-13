"use client";

import { useRef, type ReactNode } from "react";
import Image from "next/image";
import { X } from "lucide-react";
import { useMessages } from "@/components/i18n/i18n-provider";

/**
 * A screenshot that opens full size on the same page, over a dark backdrop, with an X at the top right.
 * Escape, the X or a click outside the image closes it.
 */
export function ZoomableShot({
  src,
  width,
  height,
  alt,
  children,
}: {
  src: string;
  width: number;
  height: number;
  alt: string;
  children: ReactNode;
}) {
  const dialog = useRef<HTMLDialogElement>(null);
  const { t } = useMessages();
  return (
    <>
      <button type="button" onClick={() => dialog.current?.showModal()} className="block w-full cursor-zoom-in" aria-label={t.guide.zoom(alt)}>
        {children}
      </button>
      <dialog
        ref={dialog}
        aria-label={alt}
        className="m-0 h-dvh max-h-none w-screen max-w-none bg-transparent p-0 backdrop:bg-black/85 backdrop:backdrop-blur-sm"
        onClick={(e) => {
          if (e.target === e.currentTarget) dialog.current?.close();
        }}
      >
        <button
          type="button"
          onClick={() => dialog.current?.close()}
          aria-label={t.guide.closeZoom}
          className="fixed right-4 top-4 z-10 grid h-10 w-10 place-items-center rounded-full border border-white/20 bg-black/70 text-white transition-colors hover:bg-black"
        >
          <X className="h-5 w-5" />
        </button>
        {/* The dialog fills the screen; clicks on its empty area (not the image) close it */}
        <div
          className="flex min-h-full items-center justify-center p-4 sm:p-10"
          onClick={(e) => {
            if (e.target === e.currentTarget) dialog.current?.close();
          }}
        >
          <Image
            src={src}
            width={width}
            height={height}
            alt={alt}
            sizes="100vw"
            className="h-auto max-h-[calc(100dvh-5rem)] w-auto max-w-full rounded-lg bg-white shadow-2xl"
          />
        </div>
      </dialog>
    </>
  );
}
