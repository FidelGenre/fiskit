"use client";

import { useState } from "react";
import { Check, Copy } from "lucide-react";
import { Button } from "@/components/ui/button";
import { useMessages } from "@/components/i18n/i18n-provider";

export function CopyButton({ value, label }: { value: string; label?: string }) {
  const [copied, setCopied] = useState(false);
  const { t } = useMessages();
  const name = label ?? t.common.copy;
  return (
    <Button
      type="button"
      variant="ghost"
      size="icon"
      aria-label={copied ? t.common.copied : name}
      title={copied ? t.common.copied : name}
      onClick={async () => {
        await navigator.clipboard.writeText(value);
        setCopied(true);
        setTimeout(() => setCopied(false), 1600);
      }}
    >
      {copied ? <Check className="h-4 w-4 text-good" /> : <Copy className="h-4 w-4" />}
    </Button>
  );
}
