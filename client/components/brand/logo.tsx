import Image from "next/image";
import { IS_BETA, PRODUCT_NAME } from "@/lib/brand";
import iconLight from "@/public/brand/icon-light.png";

/** Icon and name. The site and the dashboard are dark, so the icon is the white one. */
export function Logo() {
  return (
    <div className="flex items-center gap-2.5">
      <Image src={iconLight} alt="" width={28} height={28} className="h-7 w-7" priority />
      <span className="text-sm font-semibold tracking-tight">{PRODUCT_NAME}</span>
      {IS_BETA && (
        <span className="rounded-full border border-accent/40 bg-accent/10 px-1.5 py-px text-[10px] font-medium uppercase leading-4 tracking-wide text-accent">
          Beta
        </span>
      )}
    </div>
  );
}
