# syntax=docker/dockerfile:1

FROM node:24.24.0-alpine3.24 AS build
WORKDIR /frontend

COPY package.json package-lock.json ./
RUN npm ci

COPY . .
# O Vite grava estas variáveis no JavaScript durante o build, e a CSP usa a mesma origem:
# trocar o provedor exige reconstruir a imagem.
ARG VITE_OIDC_AUTHORITY=http://localhost:8180/realms/shortener
ARG VITE_OIDC_CLIENT_ID=shortener-frontend
RUN VITE_OIDC_AUTHORITY="$VITE_OIDC_AUTHORITY" VITE_OIDC_CLIENT_ID="$VITE_OIDC_CLIENT_ID" npm run build
# Um checkout no Windows pode trazer CRLF, que o shell não aceita, e perder a permissão de execução,
# sem a qual o entrypoint ignora o script.
RUN find nginx -type f -exec sed -i 's/\r$//' {} + \
    && chmod +x nginx/preparo/15-configuracao.envsh \
    && VITE_OIDC_AUTHORITY="$VITE_OIDC_AUTHORITY" node nginx/preparo/preparar-csp.mjs

# Já roda sem root (uid 101) e escuta na 8080.
FROM nginxinc/nginx-unprivileged:1.30.6-alpine3.24
# Endereço público, o único host aceito. Em https, o TLS termina em um proxy à frente, cujo IP vai em
# TRUSTED_PROXIES. Um valor inválido impede o contêiner de subir.
ENV PUBLIC_URL=http://localhost:8080 \
    TRUSTED_PROXIES=
# A configuração da imagem base atenderia a qualquer host se o template não fosse aplicado.
RUN rm /etc/nginx/conf.d/default.conf
COPY --from=build /frontend/nginx/preparo/15-configuracao.envsh /docker-entrypoint.d/
COPY --from=build /frontend/nginx/templates/ /etc/nginx/templates/
COPY --from=build /frontend/nginx/snippets/ /etc/nginx/snippets/
COPY --from=build /frontend/nginx/csp/ /etc/nginx/csp/
COPY --from=build /frontend/nginx/errors/ /usr/share/nginx/errors/
COPY --from=build /frontend/dist/ /usr/share/nginx/html/app/
EXPOSE 8080
