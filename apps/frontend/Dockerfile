# syntax=docker/dockerfile:1.7

ARG NODE_VERSION=24.19.0-alpine
ARG NGINX_VERSION=1.28.2-alpine

FROM node:${NODE_VERSION} AS builder
WORKDIR /workspace

COPY package.json package-lock.json ./
RUN --mount=type=cache,id=fork-frontend-npm,target=/root/.npm \
    npm ci

COPY . .
RUN npm run build

FROM nginxinc/nginx-unprivileged:${NGINX_VERSION} AS runtime

ENV BACKEND_UPSTREAM=http://backend:8080 \
    PUBLIC_SCHEME=http

COPY nginx/nginx.conf /etc/nginx/nginx.conf
COPY nginx/default.conf.template /etc/nginx/templates/default.conf.template
COPY --chmod=0755 nginx/entrypoint.sh /usr/local/bin/fork-nginx-entrypoint
COPY --from=builder /workspace/build /usr/share/nginx/html

EXPOSE 8080

HEALTHCHECK --interval=10s --timeout=3s --start-period=5s --retries=5 \
    CMD wget -qO- http://127.0.0.1:8080/healthz | grep -qx ok || exit 1

ENTRYPOINT ["/usr/local/bin/fork-nginx-entrypoint"]
CMD ["nginx", "-g", "daemon off;"]

STOPSIGNAL SIGQUIT
