# Production image for the Next.js server, using Next's standalone output.
# next.config.js reads its settings at BUILD time (the /api rewrite target, CSP image and S3 hosts,
# the Mapbox token), so they are build args. Changing one means rebuilding the image.

FROM node:22-alpine AS deps
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci

FROM node:22-alpine AS build
WORKDIR /app
COPY --from=deps /app/node_modules node_modules
COPY . .
ARG BACKEND_URL=http://api:8080
ARG NEXT_PUBLIC_MAPBOX_TOKEN=
# Empty means next.config.js uses its defaults; they must match the API's images.* settings.
ARG IMAGES_BASE_URL=
ARG IMAGES_BUCKET=
ARG IMAGES_REGION=
ENV NEXT_OUTPUT=standalone NEXT_TELEMETRY_DISABLED=1
RUN npm run build

FROM node:22-alpine
WORKDIR /app
ENV NODE_ENV=production NEXT_TELEMETRY_DISABLED=1 HOSTNAME=0.0.0.0 PORT=3000
COPY --from=build --chown=node:node /app/public public
COPY --from=build --chown=node:node /app/.next/standalone ./
COPY --from=build --chown=node:node /app/.next/static .next/static
USER node
EXPOSE 3000
CMD ["node", "server.js"]
