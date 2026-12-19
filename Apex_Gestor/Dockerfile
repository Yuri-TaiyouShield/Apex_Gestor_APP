# Base build: Node.js 22 Bookworm Slim pinada por digest SHA-256
FROM node:22-bookworm-slim@sha256:be979e5523c76fa4d5ca4ebd3099078f220aa47ec39c48ad5b5df9314debd6eb AS build

ARG BUILD_SCRIPT=build:web:client:secure

WORKDIR /workspace
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci

COPY . .
RUN npm run lint && npm run "${BUILD_SCRIPT}" \
  && node -e 'const fs = require("fs"); const p = "dist/apex-gestor/browser/index.html"; const h = fs.readFileSync(p, "utf8"); if (!h.includes("</head>")) throw new Error("</head> ausente"); if (!h.includes("apex-api-mode")) { fs.writeFileSync(p, h.replace("</head>", "  <meta name=\"apex-api-mode\" content=\"same-origin\">\n</head>")); }' \
  && grep -q 'apex-api-mode' dist/apex-gestor/browser/index.html \
  && npm run security:manifest

# Runtime unprivileged Nginx (UID/GID 101, porta 8080, sem root e sem ferramentas extras)
FROM nginxinc/nginx-unprivileged:alpine@sha256:b5047b9b76845eac124358373c6852377c52e4b05834a47647e955dd91cb8f1e

USER 0
RUN apk upgrade --no-cache

ENV NGINX_ENVSUBST_FILTER="^APEX_" \
    APEX_BACKEND_HOST="backend-api" \
    APEX_BACKEND_PORT="8080" \
    APEX_TRUST_X_FORWARDED_PROTO="false"

COPY --chown=101:101 nginx.conf.template /etc/nginx/templates/default.conf.template
COPY --chown=101:101 --from=build /workspace/dist/apex-gestor/browser /usr/share/nginx/html

USER 101:101
EXPOSE 8080

HEALTHCHECK --interval=10s --timeout=3s --start-period=15s --retries=6 \
  CMD ["wget", "-qO-", "http://127.0.0.1:8080/healthz"]
