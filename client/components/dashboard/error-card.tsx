import { PlugZap } from "lucide-react";
import { Card } from "@/components/ui/card";

export function ErrorCard({ message }: { message: string }) {
  return (
    <Card className="flex items-start gap-3 p-5">
      <PlugZap className="mt-0.5 h-4 w-4 shrink-0 text-critical" aria-hidden />
      <div>
        <p className="text-sm font-medium">No se pudieron cargar los datos</p>
        <p className="mt-1 text-[13px] text-muted">{message}</p>
      </div>
    </Card>
  );
}
