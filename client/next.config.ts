import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  cacheComponents: true,
  partialPrefetching: true,
  // Minimal Docker image: next build leaves a self-contained server in .next/standalone
  output: "standalone",
  // Zero-downtime deploys: with one id per release, if a browser still open on the old version
  // talks to a new server, Next reloads the page instead of failing.
  // If unset, Next uses its default behavior (fine locally).
  // Vercel gives every deployment its own id (VERCEL_DEPLOYMENT_ID) at build time.
  deploymentId: process.env.DEPLOYMENT_ID || process.env.VERCEL_DEPLOYMENT_ID || undefined,
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
        as: "*.css",
      },
    },
  },
};

export default nextConfig;
