# syntax=docker/dockerfile:1
FROM node:24-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
RUN npm run build

FROM alpine:3.22 AS artifacts
WORKDIR /dist
COPY --from=build /app/dist ./
CMD ["sh", "-c", "rm -rf /out/* && cp -a /dist/. /out/"]
