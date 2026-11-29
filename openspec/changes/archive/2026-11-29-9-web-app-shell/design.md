# Design

## Context

See proposal.md for why. The current state that shapes the approach:

- `compose.yaml` runs PostgreSQL, Kafka, the embedding server, the ingester and Answering, all on Compose's default network. Host ports bind to `127.0.0.1` only. The ingester exposes only its management port, 8081, on that network (#3 design D9).
- Answering serves `/actuator/health` on its API port, 8080, with only `health` exposed. It has no CORS configuration.
- `scripts/compose-smoke.sh` requires every service to define a health check, and checks each deployable's database connections by matching the container's IP address against `pg_stat_activity`. Its template reads every network the container is on, so a second network breaks that match.
- Only `build`, `compose-smoke` and `evaluationTest` are required checks on `main`. Branch protection is outside this change.
- `.dockerignore` sits at the repository root, because both deployable images build from the root context and `COPY . .`.
- `project-structure.md` §1 puts the frontend outside the Gradle modules. `tech-stack.md` §12 says React 19.3.x and TypeScript 6.0. PRD §9 (line 245) says TypeScript 7.0.2 is now the npm latest and that "#9 chooses between 6.0 and 7".
- npm, checked 2026-11-29: `react`/`react-dom` 19.3.1, `typescript` 7.0.2 latest and 6.0.3 newest 6.0, `vite` 8.4.0, `@vitejs/plugin-react` 6.3.0, `eslint` 10.16.0, `@eslint/js` 10.0.1, `typescript-eslint` 8.74.0 (peer `typescript >=4.8.4 <6.1.0`), `eslint-plugin-react-hooks` 7.1.1, `globals` 17.14.0, `vitest` 5.1.2, `@types/react` 19.3.3, `@types/react-dom` 19.3.0. Node 26.13.1 is the newest LTS (Lithium), and `node:26.13.1-alpine` exists on Docker Hub. `nginx:1.30.8-alpine` is the current stable line.
- The local Node is 23.10, which is outside the engines of `eslint` 10 and `vitest` 5.

## Goals / Non-Goals

**Goals:**
- A web app that later epics extend by adding screens and API calls, with no tooling work.
- One place that says where Answering is, set at start-up, and no way for the web app to reach the ingester.
- Web errors fail the required `build` check.

**Non-Goals:**
- Routing, styling systems, component libraries, data-fetching libraries, or an API client generated from `answering-api`.
- A production image, TLS, caching headers or compression.
- Browser end-to-end tests.

## Decisions

### D1. TypeScript 6.0.3, not 7 — decided without the owner

PRD §9 leaves the choice to this ticket, and the ticket and `tech-stack.md` §12 both say 6.0. TypeScript 7 is the Go compiler. `typescript-eslint` 8.74.0, the newest release, declares `typescript <6.1.0` as its peer, so on 7 the type-aware lint wouldn't be supported. 6.0.3 is the newest 6.0 release. Revisit when `typescript-eslint` supports 7. PRD §9 and `tech-stack.md` §12 record the choice and the reason.

Alternative: TypeScript 7 with lint rules that don't need type information. Rejected, because it loses the type-aware rules and runs a lint toolchain on an unsupported peer.

### D2. Toolchain: npm, Vite, ESLint flat config, Vitest; Node pinned once — decided without the owner

- **npm** with a committed `package-lock.json`, installed with `npm ci`. `.npmrc` sets `save-exact=true` and `engine-strict=true`, so new dependencies are exact and the wrong Node fails at install.
- **Vite** 8.4.0 with `@vitejs/plugin-react` 6.3.0 for the dev server and the production build. The build runs `tsc -b` first, so a type error fails it.
- **ESLint** 10.16.0 flat config with `@eslint/js`, `typescript-eslint` (strict type-checked rules) and `eslint-plugin-react-hooks`, run with `--max-warnings 0` so a warning fails.
- **Vitest** 5.1.2 with jsdom and Testing Library for the component test. Testing Library and jsdom versions are confirmed on npm when they're installed (task 1.2) and recorded in PRD §9.
- **Node 26.13.1 (LTS)** pinned exactly in `web/.nvmrc`. CI reads it through `setup-node`'s `node-version-file`. `package.json` `engines` is `>=26.13.1 <27`, so with `engine-strict` a Node 26 patch newer than the pin still installs, and anything older or another major fails. The web image's `FROM node:<version>-alpine` cannot read a file, so the lint step runs `web/scripts/check-node-pin.mjs`, which fails when the Dockerfile's Node version differs from `.nvmrc`. The script reads `../docker/web.Dockerfile`, which is outside the image's build context, so the image build runs only `npm ci` and `npm run build`, never `lint`. A second lint-time script, `web/scripts/check-manifest.mjs`, fails when a `package.json` version isn't exact or the web sources name the ingester. Every npm command in this change runs under Node 26.13.1, in a container if the host has another version, because the host's Node 23 is outside the engines.

The owner confirmed on 2026-11-29 that the web app stays a Vite single-page app, not Next.js: Next.js's server rendering, server actions and route handlers need a Node server, which would put a second API in front of Answering (ADR 0019, system design §4), and its strengths (search visibility, public pages) don't apply to a logged-in tool. Routing and data loading are chosen when E3 adds screens.

Alternatives: pnpm or Yarn (an extra tool to install everywhere for no gain at this size); a Gradle module that wraps npm (rejected: `project-structure.md` §1 keeps the frontend outside the Gradle modules, and it would make `./gradlew build` need Node).

### D3. Same-origin forwarding to Answering — confirmed by the owner (2026-11-29), recorded in system design §4

The browser calls `/answering/...` on the web app's own origin. In Compose, the web image's nginx forwards `/answering/` to `${ANSWERING_BASE_URL}/`, with the prefix stripped, so `/answering/actuator/health` reaches Answering's `/actuator/health`. The official nginx image fills `ANSWERING_BASE_URL` into its config template when the container starts. Compose sets it to `http://answering:8080`. The Vite dev server reads the same variable, with `http://localhost:8080` as the default, and forwards the same path.

So the address of Answering exists in exactly one configured place per environment, it is not baked into the built files, and Answering needs no CORS. Later login with an HTTP-only session cookie (system design §18, E5) also works on one origin. `project-structure.md` lists CORS under Answering's `WebConfig`; task 5.2 changes that note to say CORS is needed only if a client is ever served from another origin.

Alternatives:
- A build-time `VITE_*` base URL with CORS on Answering. Rejected: Vite bakes the value into the bundle, so a Compose `environment:` value never reaches it, and it needs CORS code in Answering, which this ticket doesn't otherwise touch.
- A runtime `config.json` read by the app, still cross-origin. Rejected for the same CORS reason.

### D4. CI: web steps inside the required `build` job — decided without the owner

The `build` job gains steps before `./gradlew build`, so a cheap web error fails fast: `actions/setup-node` (major confirmed when written) with `node-version-file: web/.nvmrc` and the npm cache keyed on the lockfile, then in `web/`: `npm ci`, `npm run lint`, `npm run typecheck`, `npm test` and `npm run build`. A web error then fails a required check and blocks the merge.

A separate `web` job would be clearer in the checks list, but it would not be a required check, so it could fail without blocking the merge. Making it required changes branch protection, which is the owner's. The web image build in `compose-smoke` also catches a broken build.

### D5. Compose: a `web` service on its own network — decided without the owner

- **Image:** `docker/web.Dockerfile`, two stages: `node:26.13.1-alpine` runs `npm ci` and `npm run build`; `nginx:1.30.8-alpine` serves `dist/` with `web/nginx/default.conf.template` copied to `/etc/nginx/templates/default.conf.template`. The image's entrypoint writes it over the stock `/etc/nginx/conf.d/default.conf`, so there is one server and the stock welcome page can't answer `/`. The entrypoint substitutes only variables set in the environment, so nginx's own `$uri` stays intact. The build context is `web/`, with its own `web/.dockerignore` (`node_modules`, `dist`, `coverage`). The root `.dockerignore` gains `web`, so web changes don't enter or invalidate the deployable images' context.
- **Config:** `ANSWERING_BASE_URL: http://answering:8080`. No other variable.
- **Port:** `127.0.0.1:3000:80`.
- **Health check:** `wget -q -O /dev/null http://127.0.0.1/` (BusyBox `wget` is in the Alpine image). It tests that nginx serves the page, not that Answering is up; Answering has its own check.
- **Start order:** `depends_on: answering: condition: service_healthy`.
- **Networks:** a new `web` network holds the web app and Answering. Answering stays on `default` too. The web app is on `web` only, so it can't resolve the ingester, PostgreSQL or Kafka. This turns "no configuration pointing at the ingester" into something the runtime enforces.
- **Smoke script fix:** `check_connections` reads the deployable's IP on the `default` network only (`{{(index .NetworkSettings.Networks "stablecoin-agent_default").IPAddress}}`), since Answering now has two. The name is stable because `compose.yaml` sets `name: stablecoin-agent`.

nginx resolves `answering` once at start. If Answering alone is recreated with a new IP, the web app returns 502 until it is restarted too (see Risks).

### D6. Landing page

One `App` component, rendered into `#root`. On mount it fetches `/answering/actuator/health` with a 5 s timeout through `AbortController`, then shows:

- **checking**: while the request is in flight;
- **reachable**: a JSON body with `status: "UP"`;
- **answering but not up**: a JSON body whose `status` is another string, such as `DOWN` with HTTP 503 (the status is named on the page);
- **not reachable**: a network error, a timeout, or a body that isn't a health JSON (for example nginx's 502 page when Answering is down).

The health call sits in one small module (`answeringHealth.ts`) so the page doesn't know the path, and later API calls go next to it. The component test stubs `fetch`, covers each outcome, and asserts that the request goes to the relative path `/answering/actuator/health`, so renaming the path breaks a test. Test names start with `should`, as in the Java testing standards.

### D7. Smoke checks for the web app

Added to `scripts/compose-smoke.sh`, run in the first pass and again after the restart:

- `curl` from the host to `http://127.0.0.1:3000/` returns HTML containing the app's root element, the page's module script is served as JavaScript, and a missing `/assets/` file is a 404 (nginx serves the page as a fallback only outside `/assets/`).
- The web port is published on `127.0.0.1:3000` only.
- `curl` to `http://127.0.0.1:3000/answering/actuator/health` returns `"status":"UP"`.
- **Positive control:** `docker compose exec -T web wget -q -T 5 -O - http://answering:8080/actuator/health` returns `"status":"UP"`, so `wget` exists and the container is running.
- `wget` from the web container to the ingester, PostgreSQL, Kafka and the embedding server each fails **and** says the name can't be resolved (BusyBox prints `bad address '<host>'`), so it fails for the right reason.
- The resolved Compose config of `web` (`docker compose config --format json | jq '.services.web'`), `nginx -T` inside the container and the files under `/usr/share/nginx/html` contain no `ingester` (case-insensitive).
- The served files contain no Answering address (`answering:`, `localhost` or `:8080`). `http://` alone can't be the test: React's bundle holds the W3C namespace URLs.
- The address in `nginx -T`'s `proxy_pass` equals the container's `printenv ANSWERING_BASE_URL`, not a hard-coded string.
- Every command whose output a check reads must succeed and return something, so a broken command can't read as a pass.

### D8. Docs

README: Node 26.13.1 or a later 26.x release as a prerequisite for working on the web app outside Docker, the web app's address in the services table, and the commands from `web/` (`npm ci`, `npm run dev`, `npm run lint`, `npm run typecheck`, `npm test`, `npm run build`). PRD §9: React, TypeScript (decided 6.0.3, with the reason), Node, Vite, ESLint, typescript-eslint, Vitest, Testing Library, jsdom and nginx rows, checked on 2026-11-29. `tech-stack.md` §11–§12: the same versions, and the local-runtime row now lists the web app.

## Risks / Trade-offs

- [A required `build` check now also needs npm, so an npm registry outage fails it] → the npm cache in `setup-node`; re-run.
- [nginx resolves Answering once at start, so recreating Answering alone can leave the web app returning 502] → restart the web app too; local-only (Stage 1). A resolver with a variable `proxy_pass` is possible later.
- [Node 26 is newer than the host's Node 23] → `engine-strict` fails early; README names Node 26; local runs use the container.
- [`typescript-eslint` may lag TypeScript 6.0 patch releases] → versions are exact; upgrades are deliberate.
- [nginx and the Vite dev server send `X-Forwarded-Prefix /answering` and the browser's `Host`, but Answering doesn't read forwarded headers yet, so a redirect or cookie path it builds would miss the `/answering` prefix] → when Answering starts issuing redirects or cookies (login, E5), it sets `server.forward-headers-strategy=framework`.
- [System design §13 plans server-sent events on `/questions/{id}/events`, which will go through this nginx forward, and nginx buffers responses by default] → the epic that adds streaming sets `proxy_buffering off` and `proxy_http_version 1.1` on that path.

## Migration Plan

Additive. `docker compose up --build` builds the new image. Rollback is reverting the change.
