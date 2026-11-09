import type { MetadataRoute } from "next";
import { SITE_URL } from "@/lib/public-api";

/** Public pages can be indexed; the dashboard, admin and API routes cannot. */
export default function robots(): MetadataRoute.Robots {
  return {
    rules: { userAgent: "*", allow: "/", disallow: ["/dashboard", "/admin", "/api/"] },
    sitemap: `${SITE_URL}/sitemap.xml`,
  };
}
