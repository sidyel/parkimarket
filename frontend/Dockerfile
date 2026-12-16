# Préfixe du registre des images officielles ; vide = Docker Hub.
ARG BASE=
# Deux images : « nginx » (point d'entrée) et « ssr » (rendu serveur Angular, ENF-07).
FROM ${BASE}node:24-alpine AS build
WORKDIR /app
COPY package.json package-lock.json .npmrc ./
RUN npm ci --no-audit --no-fund
COPY . .
RUN npm run build

FROM ${BASE}node:24-alpine AS ssr
WORKDIR /app
ENV NODE_ENV=production PORT=4000
COPY --from=build /app/dist/frontend ./dist/frontend
USER node
EXPOSE 4000
CMD ["node", "dist/frontend/server/server.mjs"]

FROM ${BASE}nginx:stable-alpine AS nginx
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist/frontend/browser /usr/share/nginx/html
EXPOSE 80
