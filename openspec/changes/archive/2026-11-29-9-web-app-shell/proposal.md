# Proposal

Implements #9 (E1: Web app shell). Parent epic: #1 (E1: Walking skeleton).

## Why

After #3–#8 the backend runs end to end in Compose, but there is no web app: no React/TypeScript project, no frontend build or lint in CI, and no Compose service for it. E3 and E4 add the first screens. If they also had to set up the toolchain, the build, the serving and the connection to Answering, the first feature epic would be fixing tooling. This ticket builds an empty shell once, and its landing page proves the one connection the web app may have: to Answering (ADR 0019, system design §4).

## What Changes

- **A React 19.3 and TypeScript 6.0 web app in `web/`**, outside the Gradle build (project-structure §1). Every npm version is confirmed on npm and pinned exactly, with a committed lockfile and one pinned Node version (design D1, D2).
- **The landing page** calls Answering's health endpoint and shows whether Answering is reachable. A component test covers each outcome: reachable, answering but not up, and not reachable.
- **One configured address for Answering.** The browser calls a fixed path on the web app's own origin, and the web server forwards it to Answering at a base URL set in configuration. The Vite dev server forwards the same path the same way (design D3). Nothing in the web app names the ingester.
- **CI:** the existing required `build` check also installs, lints, type-checks, tests and builds the web app, so a web app error fails the pipeline and blocks the merge (design D4).
- **Compose:** a `web` service, built from `web/` and served on `127.0.0.1:3000`. It has a health check, starts after Answering is healthy, and sits on its own network with Answering only, so it cannot reach the ingester (design D5).
- **Compose smoke check:** it also checks that the web app serves its page from the host, that a health request through the web app reaches Answering, that the web app cannot reach the ingester, and that the web service's configuration doesn't name the ingester.
- **Docs:** README run instructions for the web app. PRD §9 and tech-stack §12 record the confirmed frontend versions and the TypeScript 6.0-or-7 decision that PRD §9 left to this ticket.

## Capabilities

### New Capabilities

- `web/app-shell`: what the web app shell does: its landing page shows whether Answering is reachable, it reaches Answering only through one configured base URL, it has no configuration for the ingester, and its build and lint fail on errors.

### Modified Capabilities

- `runtime/local-stack`: the local system also starts the web app, which has a health check, starts after Answering is healthy, is published to the host, and can reach only Answering. The README gives the web app's run instructions.
- `build/ci`: the build check also builds, lints and tests the web app, and the Compose smoke check also checks the web app.
- `build/dependency-versions`: the catalog rule is scoped to the Gradle build; the web app pins its npm versions exactly with a lockfile and one Node pin; PRD §9 also records the frontend versions and the TypeScript choice.

## Relies on

- [ADR 0019](../../../docs/adr/0019-two-deployables-ingester-and-answering.md): Answering is the only service with an API; the ingester serves none.
- [ADR 0014](../../../docs/adr/0014-java-spring-stack.md): React (TypeScript) frontend.
- [ADR 0011](../../../docs/adr/0011-staged-hosting-and-data-restriction.md): Stage 1 is local; production hosting is Stage 2.
- System design §4 (the web app talks only to Answering; this change adds the same-origin rule there, confirmed by the owner), §5 (deployables and modules) and §18 (the session is an HTTP-only cookie, which one origin keeps simple).
- PRD §9: frontend row, and the React and TypeScript version rows, which leave the TypeScript 6.0-or-7 choice to #9.
- Standards: `project-structure.md` §1 (frontend outside the Gradle modules), `tech-stack.md` §11–§12.
- The #3 change: Compose file, smoke check, port rules (design D1, D9, D11).

## Not in this change

- Any screen beyond the landing page: login, Questions, Answers, Profiles (E3, E4, E5).
- CORS on Answering. The same-origin forward makes it unnecessary for now (design D3).
- A UI component library, routing, state management or an API client generated from `answering-api`.
- End-to-end browser tests (Playwright). The landing page is covered by a component test and by the smoke check's request through the web app.
- A production web image or hosting (Stage 2).
- Changing branch protection: the web checks run inside the existing required `build` check.

## Impact

- New: `web/` (package.json, lockfile, Vite, ESLint and TypeScript config, source, tests), `docker/web.Dockerfile`, `web/nginx/default.conf.template`.
- Changed: `compose.yaml` (web service and network), `scripts/compose-smoke.sh`, `.github/workflows/ci.yml`, `.dockerignore`, `README.md`, `docs/PRD.md` §9, `docs/standards/tech-stack.md`, `docs/standards/project-structure.md` (the CORS note on Answering's `WebConfig`).
- No change to either deployable's code.
