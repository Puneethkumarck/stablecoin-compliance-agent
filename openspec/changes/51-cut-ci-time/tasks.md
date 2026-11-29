# Tasks

## 1. Parallel execution and the build cache (D1, D2)

- [x] 1.1 Add TestKit tests in `build-logic` (functional tier) per D2, each fixture with its own local build-cache folder: below-threshold tests run `check --build-cache`, delete `build/`, run again with `test` `FROM_CACHE` and the gate `FAILED`; the at-threshold mirror passes with `test` `FROM_CACHE`; the no-tests fixture fails twice; the empty-tier fixture passes `build --build-cache`; verify they pass
- [x] 1.2 Mark `evaluationTest` never cacheable and never up to date in `sca.evaluation-test`, with a TestKit test (functional tier) that runs `evaluationTest --build-cache` twice and expects the task to run both times (not `FROM_CACHE` or `UP_TO_DATE`); verify it fails before the change and passes after
- [x] 1.3 Add the root `gradle.properties` with `org.gradle.parallel=true` and `org.gradle.caching=true`; verify a cold `./gradlew build` passes with the test counts unchanged from `main`, and that `./gradlew clean build` right after it reports the test tasks, `:build-logic:functionalTest` included, `FROM-CACHE`; record both times

## 2. Change detection (D4, D6)

- [x] 2.1 Write `scripts/ci-changes-test.sh` (a shell test; no Gradle tier) with the D6 cases (documentation only, web source only, each web runtime path, `docker/web.Dockerfile`, `compose.yaml`, backend files, a mix, moved files, a base that moved past the merge base, empty / all-zero / unknown base), each throwaway repository with its own git identity, expecting the `code`, `gradle` and `smoke` values of D4; verify it fails against today's script
- [x] 2.2 Extend `scripts/ci-changes.sh` to print and write `code`, `gradle` and `smoke`, diff with `--no-renames`, with any doubt setting all three to `true`, and update its header comment; verify `scripts/ci-changes-test.sh` passes on macOS bash 3.2 and in `bash:5` in Docker

## 3. Workflows (D4, D5, D6)

- [x] 3.1 In `.github/workflows/ci.yml`: run `scripts/ci-changes-test.sh` in `changes` before the decision step; expose `gradle` and `smoke`; run the test again as the first step of `build`; gate `setup-java`, `setup-gradle` and `./gradlew build` on `gradle != 'false'`; gate `compose-smoke` on `smoke != 'false'`; update the comments (D8 table); verify actionlint passes
- [x] 3.2 In `.github/workflows/evaluation.yml`: run the test before the decision step, expose `gradle` and gate `evaluationTest` on it; update the comments; verify actionlint passes

## 4. Smoke image build (D7)

- [x] 4.1 Split `docker/app.Dockerfile` into one `build` stage that runs both `bootJar` tasks and two final stages `ingester` and `answering`; set `build.target` in `compose.yaml`; verify after `docker builder prune -af` that `docker compose build ingester answering` runs Gradle once, each image holds its own jar, record the image-build time, and verify `scripts/compose-smoke.sh` passes

## 5. Docs (D8)

- [ ] 5.1 Update every site in the D8 table to its new rule, citing the owner's decision on #51; verify each site reads as the table's "After" column and `git grep -n "more than documentation"` finds nothing outside `openspec/changes/archive/`

## 6. CI evidence

- [ ] 6.1 Push one temporary commit with `cache-read-only: false` on the `build` job's `setup-gradle` and wait for its run to finish; verify its `./gradlew build` takes at least 30% less than 270 s and the smoke job's log shows one `bootJar` run and an image build shorter than ~2 min; re-run its `build` job and verify the log shows `FROM-CACHE`; push the revert, and verify all three checks pass on the new head; record the before-and-after table and the run links in the pull request body
- [ ] 6.2 Open throwaway pull requests into this branch from `probe/51-*` branches, one changing only a `web/src/` file and one only a `web/nginx/` file, and wait for their runs; verify the first reports all three checks passed with `./gradlew build`, smoke and evaluation not run, and the second runs smoke and skips `./gradlew build` and evaluation; record the results in this pull request, then close them and delete their branches

## 7. Final checks

- [ ] 7.1 Run `./gradlew spotlessApply` and `./gradlew build`; verify it is green and the docs from 5.1 are committed

## Workflow follow-up

- Archive the change as the last commit on the branch once review is done.
