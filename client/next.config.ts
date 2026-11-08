import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  cacheComponents: true,
  partialPrefetching: true,
  // Imagen mínima para Docker: next build deja en .next/standalone un servidor con solo lo necesario
  // Minimal Docker image: next build leaves a self-contained server in .next/standalone
  output: "standalone",
  // Despliegues sin cortes / zero-downtime deploys: con un id por versión, si un navegador abierto
  // con la versión vieja habla con un servidor nuevo, Next recarga la página en lugar de fallar.
  // Si no se define, Next usa el comportamiento por defecto (sirve igual en local).
  deploymentId: process.env.DEPLOYMENT_ID || undefined,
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
