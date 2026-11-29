# syntax=docker/dockerfile:1
# The web app image (design D5): Node builds the static files, nginx serves them and forwards /answering/ to
# Answering at ANSWERING_BASE_URL. Build context: web/. Local runs and the Compose smoke check only.

# The Node version must equal web/.nvmrc; `npm run lint` checks it.
FROM node:26.13.1-alpine AS build
WORKDIR /web
COPY package.json package-lock.json .npmrc ./
RUN --mount=type=cache,target=/root/.npm npm ci
COPY . .
RUN npm run build

FROM nginx:1.30.8-alpine
# The image's entrypoint fills ${ANSWERING_BASE_URL} into the template and writes it over the stock
# conf.d/default.conf, so this is the only server.
COPY nginx/default.conf.template /etc/nginx/templates/default.conf.template
COPY --from=build /web/dist /usr/share/nginx/html
