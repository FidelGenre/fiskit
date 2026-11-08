# syntax=docker/dockerfile:1
# Imagen del dashboard (Next.js, salida standalone). / Dashboard image.
#   docker build -t fiskit-dashboard \
#     --build-arg DEPLOYMENT_ID=$(git rev-parse --short HEAD) \
#     --secret id=actions_key,env=NEXT_SERVER_ACTIONS_ENCRYPTION_KEY client/
#
# Despliegue sin cortes / zero-downtime deploys:
# - DEPLOYMENT_ID distinto en cada versión: un navegador abierto con la versión vieja recarga la
#   página en lugar de fallar al hablar con un servidor nuevo.
# - NEXT_SERVER_ACTIONS_ENCRYPTION_KEY igual en todas las versiones e instancias: si no, los
#   formularios abiertos antes del despliegue fallan con "Failed to find Server Action".
#   Se pasa como secreto de build para que no quede en el historial de la imagen.
# - node corre como PID 1: con SIGTERM termina los pedidos en curso antes de salir.

FROM node:22-alpine AS deps
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci

FROM node:22-alpine AS build
WORKDIR /app
COPY --from=deps /app/node_modules ./node_modules
COPY . .
ARG DEPLOYMENT_ID
ENV DEPLOYMENT_ID=$DEPLOYMENT_ID NEXT_TELEMETRY_DISABLED=1
RUN --mount=type=secret,id=actions_key \
    NEXT_SERVER_ACTIONS_ENCRYPTION_KEY="$(cat /run/secrets/actions_key 2>/dev/null)" npm run build

FROM node:22-alpine
WORKDIR /app
ENV NODE_ENV=production PORT=3000 HOSTNAME=0.0.0.0 NEXT_TELEMETRY_DISABLED=1
RUN addgroup -S fiskit && adduser -S fiskit -G fiskit
COPY --from=build /app/.next/standalone ./
COPY --from=build /app/.next/static ./.next/static
COPY --from=build /app/public ./public
USER fiskit
EXPOSE 3000
# Salud para el balanceador: GET /api/health / health check for the load balancer
CMD ["node", "server.js"]
