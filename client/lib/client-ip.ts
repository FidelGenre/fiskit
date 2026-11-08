import "server-only";
import { headers } from "next/headers";

/**
 * The person's IP, for the backend's per-IP attempt limit. It comes from the first X-Forwarded-For
 * value: in production the platform proxy (Vercel, a load balancer) must overwrite that header and not
 * accept the browser's, or the IP could be spoofed.
 */
export async function clientIp() {
  const requestHeaders = await headers();
  return requestHeaders.get("x-forwarded-for")?.split(",")[0]?.trim() || requestHeaders.get("x-real-ip") || "";
}
