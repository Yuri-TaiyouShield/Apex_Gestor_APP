# Base build: Node.js 22 Bookworm Slim pinada por digest SHA-256
FROM node:22-bookworm-slim@sha256:e9f565d32859f0cbfb52125eafe8be39390f24dac302dc3cdf566e8ba3ab21ee AS build

ARG BUILD_SCRIPT=build:web:client:secure

WORKDIR /workspace
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --legacy-peer-deps

COPY . .
RUN npm run lint && npm run "${BUILD_SCRIPT}" \
  && node -e 'const fs = require("fs"); const p = "dist/apex-gestor/browser/index.html"; const h = fs.readFileSync(p, "utf8"); if (!h.includes("</head>")) throw new Error("</head> ausente"); if (!h.includes("apex-api-mode")) { fs.writeFileSync(p, h.replace("</head>", "  <meta name=\"apex-api-mode\" content=\"same-origin\">\n</head>")); }' \
  && grep -q 'apex-api-mode' dist/apex-gestor/browser/index.html \
  && npm run security:manifest

# Runtime unprivileged Nginx (UID/GID 101, porta 8080, sem root e sem ferramentas extras)
FROM nginxinc/nginx-unprivileged:1.27-alpine@sha256:65e3e85dbaed8ba248841d9d58a899b6197106c23cb0ff1a132b7bfe0547e4c0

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
