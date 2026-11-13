"use client";

import { useActionState, useEffect, useRef, useState, type ReactNode } from "react";
import { createPortal } from "react-dom";
import { CheckCircle2, Loader2, X } from "lucide-react";
import { sendContact } from "@/app/auth-actions";
import { Button } from "@/components/ui/button";
import { Input, Label } from "@/components/ui/input";
import { useMessages } from "@/components/i18n/i18n-provider";
import { cn } from "@/lib/utils";

/**
 * Opens a small form instead of a mailto: link, which does nothing for people whose browser has no mail
 * app set up. The message is stored and emailed to us, with replies going to the person.
 *
 * The dialog exists only while open and is drawn at the end of the page: the button can sit inside a
 * paragraph, where a form is not valid HTML.
 *
 * @param defaultEmail filled in when the person is signed in
 */
export function ContactButton({
  className,
  children,
  defaultEmail,
}: {
  className?: string;
  children: ReactNode;
  defaultEmail?: string;
}) {
  const [open, setOpen] = useState(false);
  return (
    <>
      <button type="button" className={className} onClick={() => setOpen(true)}>
        {children}
      </button>
      {open && createPortal(<ContactDialog defaultEmail={defaultEmail} onClosed={() => setOpen(false)} />, document.body)}
    </>
  );
}

function ContactDialog({ defaultEmail, onClosed }: { defaultEmail?: string; onClosed: () => void }) {
  const dialog = useRef<HTMLDialogElement>(null);
  useEffect(() => {
    dialog.current?.showModal();
  }, []);
  return (
    <dialog
      ref={dialog}
      aria-labelledby="contact-title"
      className="m-auto w-[calc(100%-32px)] max-w-md rounded-xl border border-border bg-surface p-0 text-foreground shadow-2xl backdrop:bg-black/60 backdrop:backdrop-blur-sm"
      onClose={onClosed}
      onClick={(e) => {
        // A click on the backdrop closes it
        if (e.target === dialog.current) dialog.current?.close();
      }}
    >
      <ContactForm defaultEmail={defaultEmail} onClose={() => dialog.current?.close()} />
    </dialog>
  );
}

function ContactForm({ onClose, defaultEmail }: { onClose: () => void; defaultEmail?: string }) {
  const [state, action, pending] = useActionState(sendContact, undefined);
  const { t } = useMessages();
  const c = t.marketing.pricing.contact;
  return (
    <div className="p-6">
      <div className="flex items-start justify-between gap-4">
        <div>
          <h2 id="contact-title" className="text-lg font-semibold tracking-tight">
            {c.title}
          </h2>
          <p className="mt-1 text-[13px] leading-relaxed text-muted">{c.description}</p>
        </div>
        <button type="button" onClick={onClose} aria-label={c.close} className="-mr-2 -mt-1 rounded-md p-1.5 text-subtle hover:bg-surface-raised hover:text-foreground">
          <X className="h-4 w-4" />
        </button>
      </div>
      {state?.ok ? (
        <div role="status" className="mt-6 flex flex-col items-center gap-3 py-6 text-center">
          <CheckCircle2 className="h-6 w-6 text-good" aria-hidden />
          <p className="text-sm">{c.sent}</p>
          <Button type="button" variant="secondary" size="sm" onClick={onClose}>
            {c.close}
          </Button>
        </div>
      ) : (
        <form action={action} className="mt-5 flex flex-col gap-4">
          <div>
            <Label htmlFor="contact-email">{c.email}</Label>
            <Input
              id="contact-email"
              name="email"
              type="email"
              required
              autoComplete="email"
              defaultValue={defaultEmail}
              className="mt-2"
              aria-invalid={state?.field === "email"}
            />
          </div>
          <div>
            <Label htmlFor="contact-message">{c.message}</Label>
            <textarea
              id="contact-message"
              name="message"
              required
              rows={5}
              maxLength={4000}
              placeholder={c.placeholder}
              aria-invalid={state?.field === "message"}
              className={cn(
                "mt-2 w-full resize-y rounded-md border border-border bg-background px-3 py-2 text-sm text-foreground placeholder:text-subtle",
                "transition-colors hover:border-border-strong focus-visible:border-accent/70 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent/25",
                "aria-[invalid=true]:border-critical/70",
              )}
            />
          </div>
          {state?.error && (
            <p role="alert" className="rounded-md border border-critical/40 bg-critical/10 px-3 py-2 text-[13px]">
              {state.error}
            </p>
          )}
          <Button type="submit" className="justify-center" disabled={pending}>
            {pending && <Loader2 className="h-4 w-4 animate-spin" />}
            {pending ? c.sending : c.send}
          </Button>
        </form>
      )}
    </div>
  );
}
