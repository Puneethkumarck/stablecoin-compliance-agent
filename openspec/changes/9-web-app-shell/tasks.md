# Tasks

Every npm command runs under Node 26.13.1 (design D2): on the host if it has that version, otherwise in `node:26.13.1-alpine` with `web/` mounted.

## 1. Web app scaffold and toolchain

- [ ] 1.1 Create `web/` with `package.json` (private, `type: module`, `engines.node` `>=26.13.1 <27`, scripts `dev`, `build`, `preview`, `lint`, `typecheck`, `test`), `.nvmrc` (26.13.1), `.npmrc` (`save-exact=true`, `engine-strict=true`), `index.html` with a `#root` element, `tsconfig` files with `strict`, `vite.config.ts` and `.dockerignore`; verify the files exist
- [ ] 1.2 Re-confirm every version on npm, including Testing Library and jsdom, and install exact versions (D2: React 19.3.1, TypeScript 6.0.3, Vite 8.4.0, ESLint 10.16.0 and the rest); verify `npm ci` installs from the committed lockfile and `package.json` has no range or tag version
- [ ] 1.3 Add `eslint.config.js` (flat config: `@eslint/js`, `typescript-eslint` type-checked, `react-hooks`), with `lint` running `eslint . --max-warnings 0`; verify a deliberate unused variable fails `npm run lint` and removing it passes
- [ ] 1.4 Add `web/scripts/check-node-pin.mjs`, run by `npm run lint`, that fails when `docker/web.Dockerfile`'s `node:` version differs from `.nvmrc`; verify it fails on a mismatched version and passes on the matching one

## 2. Landing page (unit tier: Vitest component test)

- [ ] 2.1 Write failing component tests for the four outcomes in D6 (checking, reachable, answering but not up with the status named, not reachable on network error, timeout and non-health body), and one asserting the request goes to the relative path `/answering/actuator/health`, with `fetch` stubbed and test names starting `should`; verify `npm test` fails
- [ ] 2.2 Implement `answeringHealth.ts` (the `/answering/actuator/health` call with a 5 s timeout) and the `App` landing page; verify `npm test`, `npm run typecheck`, `npm run lint` and `npm run build` pass
- [ ] 2.3 Configure the Vite dev server to forward `/answering/` to `ANSWERING_BASE_URL` (default `http://localhost:8080`) with the prefix stripped; verify `npm run dev` against a local Answering shows "reachable", `grep -ri ingester web/src web/dist web/vite.config.ts` finds nothing, and `grep -rE 'answering:8080|localhost:8080|http://' web/dist` finds nothing

## 3. Web image and Compose service

- [ ] 3.1 Add `docker/web.Dockerfile` (D5: `node:26.13.1-alpine` build stage, `nginx:1.30.8-alpine` serve stage) and `web/nginx/default.conf.template` (copied to `/etc/nginx/templates/default.conf.template`, replacing the stock server) forwarding `/answering/` to `${ANSWERING_BASE_URL}/` with SPA fallback; add `web` to the root `.dockerignore`; verify `docker build -f docker/web.Dockerfile web` succeeds, the running image serves the app (not the nginx welcome page) at `/`, and `npm run lint`'s Node-pin check passes
- [ ] 3.2 Add the `web` service to `compose.yaml` (`ANSWERING_BASE_URL`, `127.0.0.1:3000:80`, health check, `depends_on` Answering healthy) and the `web` network shared with Answering only; verify `docker compose config` is valid and `docker compose up -d --wait` brings every service to healthy
- [ ] 3.3 Extend `scripts/compose-smoke.sh` with the D7 checks (page from the host, health through the web app, the Answering positive control, ingester unresolvable from the web container, no `ingester` in the web service config, nginx config or served files, no Answering address in the served files, `proxy_pass` equal to the container's `ANSWERING_BASE_URL`), run after start and after restart, and fix `check_connections` to read the default network's IP; verify `scripts/compose-smoke.sh` passes locally, and that each new check fails when its condition is broken (for example temporarily adding the web app to the default network)

## 4. CI

- [ ] 4.1 Add the web steps to the `build` job in `.github/workflows/ci.yml` (D4: before `./gradlew build`; `setup-node` v7, `node-version-file: web/.nvmrc`, npm cache on the lockfile; `npm ci`, `lint`, `typecheck`, `test`, `build` in `web/`); verify actionlint passes and the pull request's `build` check runs the web steps

## 5. Docs

- [ ] 5.1 Update `README.md` (D8: Node 26 prerequisite, web app address in the services table, the web commands `npm ci`, `dev`, `lint`, `typecheck`, `test`, `build`); verify each documented web command runs as written
- [ ] 5.2 Update PRD §9 and `docs/standards/tech-stack.md` §11–§12 with the confirmed frontend versions and the TypeScript 6.0.3 decision with its reason, and change the CORS note on `WebConfig` in `docs/standards/project-structure.md` (D3); verify the versions match `web/package.json`, `web/.nvmrc` and `docker/web.Dockerfile`

## 6. Final checks

- [ ] 6.1 Run `./gradlew spotlessApply` and `./gradlew build`; verify it is green
- [ ] 6.2 Run the web steps exactly as CI does (`npm ci`, `lint`, `typecheck`, `test`, `build` under Node 26.13.1) and `scripts/compose-smoke.sh`; verify both pass, and `git ls-files web docker openspec/changes/9-web-app-shell` lists every new file and no `node_modules` or `dist`

## Workflow follow-up

- Archive the change as the last commit on the branch once review is done.
