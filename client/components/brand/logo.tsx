import Image from "next/image";
import { PRODUCT_NAME } from "@/lib/brand";
import iconLight from "@/public/brand/icon-light.png";

/** Icon and name. The site and the dashboard are dark, so the icon is the white one. */
export function Logo() {
  return (
    <div className="flex items-center gap-2.5">
      <Image src={iconLight} alt="" width={28} height={28} className="h-7 w-7" priority />
      <span className="text-sm font-semibold tracking-tight">{PRODUCT_NAME}</span>
    </div>
  );
}
