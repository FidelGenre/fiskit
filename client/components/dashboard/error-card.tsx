import { PlugZap } from "lucide-react";
import { Card } from "@/components/ui/card";
import { getMessages } from "@/lib/i18n/server";

export async function ErrorCard({ message }: { message: string }) {
  const { t } = await getMessages();
  return (
    <Card className="flex items-start gap-3 p-5">
      <PlugZap className="mt-0.5 h-4 w-4 shrink-0 text-critical" aria-hidden />
      <div>
        <p className="text-sm font-medium">{t.dashboard.loadError}</p>
        <p className="mt-1 text-[13px] text-muted">{message}</p>
      </div>
    </Card>
  );
}
