import { Suspense } from "react";
import { TiendanubeCallback } from "@/components/dashboard/tiendanube-callback";
import { Skeleton } from "@/components/ui/skeleton";
import { currentAccount } from "@/lib/auth";
import { getMessages } from "@/lib/i18n/server";

/** Tiendanube sends the person back here with the installation code. */
export default function TiendanubeCallbackPage() {
  return (
    <Suspense fallback={<Skeleton className="h-32" />}>
      <Callback />
    </Suspense>
  );
}

/** The company's name goes in the confirmation, so the person knows where the store will be connected. */
async function Callback() {
  const [account, { t }] = await Promise.all([currentAccount(), getMessages()]);
  return <TiendanubeCallback companyName={account?.company_name ?? t.dashboard.yourCompany} />;
}
