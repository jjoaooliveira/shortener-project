# syntax=docker/dockerfile:1

FROM node:24.24.0-alpine3.24 AS build
WORKDIR /frontend

COPY package.json package-lock.json ./
RUN npm ci

COPY . .
# O Vite grava estas variáveis no JavaScript durante o build.
ARG VITE_OIDC_AUTHORITY=http://localhost:8180/realms/shortener
ARG VITE_OIDC_CLIENT_ID=shortener-frontend
RUN VITE_OIDC_AUTHORITY="$VITE_OIDC_AUTHORITY" VITE_OIDC_CLIENT_ID="$VITE_OIDC_CLIENT_ID" npm run build

# Já roda sem root (uid 101) e escuta na 8080.
FROM nginxinc/nginx-unprivileged:1.30.6-alpine3.24
COPY nginx/default.conf /etc/nginx/conf.d/default.conf
COPY nginx/snippets/ /etc/nginx/snippets/
COPY nginx/errors/ /usr/share/nginx/errors/
COPY --from=build /frontend/dist/ /usr/share/nginx/html/app/
EXPOSE 8080
