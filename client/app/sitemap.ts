import type { MetadataRoute } from "next";
import { SITE_URL } from "@/lib/public-api";

/** Public pages for search engines. */
export default function sitemap(): MetadataRoute.Sitemap {
  const pages: { path: string; priority: number }[] = [
    { path: "", priority: 1 },
    { path: "/guide", priority: 0.8 },
    { path: "/guide/mercado-pago", priority: 0.8 },
    { path: "/developers", priority: 0.8 },
    { path: "/signup", priority: 0.5 },
    { path: "/terms", priority: 0.3 },
    { path: "/privacy", priority: 0.3 },
    { path: "/security", priority: 0.4 },
  ];
  return pages.map(({ path, priority }) => ({ url: `${SITE_URL}${path}`, changeFrequency: "weekly", priority }));
}
