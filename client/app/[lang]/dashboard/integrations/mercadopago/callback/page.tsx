import { Suspense } from "react";
import { MercadoPagoCallback } from "@/components/dashboard/mercadopago-callback";
import { Skeleton } from "@/components/ui/skeleton";

/** Mercado Pago sends the person back here with the authorization code. */
export default function MercadoPagoCallbackPage() {
  return (
    <Suspense fallback={<Skeleton className="h-32" />}>
      <MercadoPagoCallback />
    </Suspense>
  );
}
