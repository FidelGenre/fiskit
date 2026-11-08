# syntax=docker/dockerfile:1
# Dashboard image (Next.js, standalone output).
#   docker build -t fiskit-dashboard \
#     --build-arg DEPLOYMENT_ID=$(git rev-parse --short HEAD) \
#     --secret id=actions_key,env=NEXT_SERVER_ACTIONS_ENCRYPTION_KEY client/
#
# Zero-downtime deploys:
# - A different DEPLOYMENT_ID per release: a browser still open on the old version reloads the page
#   instead of failing when it talks to a new server.
# - The same NEXT_SERVER_ACTIONS_ENCRYPTION_KEY across releases and instances: otherwise forms opened
#   before the deploy fail with "Failed to find Server Action".
#   It is passed as a build secret so it does not stay in the image history.
# - node runs as PID 1: on SIGTERM it finishes in-flight requests before exiting.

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
# Health check for the load balancer: GET /api/health
CMD ["node", "server.js"]
