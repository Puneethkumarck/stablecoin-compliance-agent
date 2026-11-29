# Spec Delta

## RENAMED Requirements

- FROM: `### Requirement: CI runs the Compose smoke check on every push and pull request`
- TO: `### Requirement: CI runs the Compose smoke check on pull requests`

## MODIFIED Requirements

### Requirement: CI builds every push and pull request
CI SHALL run `./gradlew build` on every push to `main` and on every pull request, unless the change is documentation-only or only documentation and web app files, and SHALL report failure when the build fails.

#### Scenario: Push triggers the build
- **WHEN** a commit is pushed to `main`
- **THEN** CI runs `./gradlew build` on it and reports the result on the commit

#### Scenario: Pull request triggers the build
- **WHEN** a pull request is opened or updated
- **THEN** CI runs `./gradlew build` on it and reports the result on the pull request

#### Scenario: A failing build fails CI
- **WHEN** `./gradlew build` fails in CI, for example because of a formatting violation, a coverage shortfall or a forbidden module dependency
- **THEN** the CI check is reported as failed

### Requirement: CI runs the evaluation suite on pull requests
CI SHALL run `./gradlew evaluationTest` on every pull request, as its own check, unless the change is documentation-only or only documentation and web app files, which cannot change an Answer. It SHALL NOT run, or report a check, for pushes. While the suite has no tests it SHALL need no secret.

#### Scenario: Pull request triggers evaluation
- **WHEN** a pull request is opened or updated
- **THEN** CI runs `./gradlew evaluationTest` as a check separate from the build, and it passes while the suite is empty

#### Scenario: Plain push skips evaluation
- **WHEN** a commit is pushed with no pull request
- **THEN** CI neither runs `evaluationTest` nor reports a skipped evaluation check on that commit

### Requirement: Build and evaluation are required to merge
A pull request into `main` SHALL NOT be mergeable, by anyone including repository administrators, until both the build check and the evaluation check have passed on its latest commit. A check skipped because the change cannot affect it, under the skip rules in this spec, counts as passed. The check names SHALL stay stable so the requirement keeps matching them.

#### Scenario: Failing evaluation blocks merge
- **WHEN** a pull request's evaluation check fails or has not run
- **THEN** GitHub does not allow it to merge into `main`

#### Scenario: Failing build blocks merge
- **WHEN** a pull request's build check fails or has not run
- **THEN** GitHub does not allow it to merge into `main`

#### Scenario: Both checks pass
- **WHEN** both checks pass on a pull request's latest commit
- **THEN** the checks no longer block the merge

### Requirement: CI runs the Compose smoke check on pull requests
CI SHALL run a Compose smoke check, as its own check with a stable name, on every pull request, unless the change is documentation-only or only documentation and web app source. It SHALL NOT run for pushes, which their pull request already checked. It SHALL start the local system from empty volumes and pass only when every service defines a health check and reports healthy. It SHALL run outside `./gradlew build`.

#### Scenario: Healthy system passes
- **WHEN** the smoke check starts the local system from empty volumes and every service reports healthy
- **THEN** the smoke check passes

#### Scenario: Unhealthy service fails
- **WHEN** any service fails to report healthy within the smoke check's time limit
- **THEN** the smoke check fails, and its output includes that service's logs

#### Scenario: Service without a health check fails
- **WHEN** a service in the local system defines no health check
- **THEN** the smoke check fails and names the service

#### Scenario: Build stays free of Compose
- **WHEN** `./gradlew build` runs
- **THEN** it builds no container image and starts no Compose service

### Requirement: Documentation-only changes skip the code checks
CI SHALL skip the build, the Compose smoke check and the evaluation suite when every file a push or pull request changes is documentation or agent tooling that no build step reads: the `docs/`, `openspec/`, `prototypes/`, `.claude/` and `.agents/` folders, Markdown files in the repository root, and `.gitignore`. Each skipped check SHALL still be reported, as skipped, so a documentation-only pull request is not left waiting on it. When CI cannot tell which files changed, it SHALL run every check.

#### Scenario: A documentation-only pull request skips the code checks
- **WHEN** a pull request changes only files under `docs/` and `openspec/`
- **THEN** the build, Compose smoke and evaluation checks are reported as skipped, and the pull request can merge

#### Scenario: Any code change runs every check
- **WHEN** a pull request changes a documentation file and any other file outside `web/`, such as a Gradle file, a Java file, a workflow, a file under `scripts/`, `compose.yaml` or Markdown under a source folder
- **THEN** CI runs the build with `./gradlew build`, the Compose smoke check and the evaluation suite

#### Scenario: Unknown changes run every check
- **WHEN** CI has no base commit to compare with, such as the first push of a new branch, or the comparison fails
- **THEN** CI runs every check

## ADDED Requirements

### Requirement: Web app changes skip the checks they cannot affect
When every changed file is documentation or under `web/`, CI SHALL run the build check's web steps but not `./gradlew build`, and SHALL skip the evaluation suite. When every changed file is documentation or web app source, CI SHALL also skip the Compose smoke check. Web app source is `web/src/`, `web/scripts/`, `web/eslint.config.js` and `web/tsconfig*.json`. Every check SHALL still report, and a skipped one counts as passed.

#### Scenario: A web source change runs only the web steps
- **WHEN** a pull request changes only files under `web/src/`
- **THEN** the build check runs the web steps and passes without running `./gradlew build`, the Compose smoke and evaluation checks are reported as skipped, and the pull request can merge

#### Scenario: A web runtime change still runs the smoke check
- **WHEN** a pull request changes only documentation and web app files, and one of them is outside web app source, such as `web/nginx/`, `web/package.json`, `web/package-lock.json`, `web/vite.config.ts`, `web/index.html`, `web/.nvmrc` or `web/.dockerignore`
- **THEN** CI runs the Compose smoke check, runs the build check's web steps without `./gradlew build`, and skips the evaluation suite

#### Scenario: The web image definition runs every check
- **WHEN** a pull request changes `docker/web.Dockerfile` or `compose.yaml`
- **THEN** CI runs the build with `./gradlew build`, the Compose smoke check and the evaluation suite

### Requirement: The change detection is tested
The rule that decides which checks a change needs SHALL have automated tests that run in the build check. They SHALL cover a documentation-only change, a web source change, a web runtime change, a backend change and an unknown base, and SHALL fail the build check when the rule gives the wrong answer for any of them.

#### Scenario: Wrong decision fails the build check
- **WHEN** the change detection would skip a check for a change that needs it, for example the smoke check for a `web/nginx/` change
- **THEN** its tests fail and the build check fails

#### Scenario: Unknown base runs everything
- **WHEN** the change detection has no base commit, or cannot diff it
- **THEN** its tests confirm that every check is needed

### Requirement: The smoke check builds the deployables in one Gradle run
The Compose smoke check SHALL build both deployables' jars in a single Gradle run, shared by both deployable images, rather than one Gradle run per image.

#### Scenario: One Gradle run for both images
- **WHEN** the smoke check builds the local system's images from an empty build cache
- **THEN** Gradle runs once and produces both deployables' jars, and each deployable's image contains its own jar

#### Scenario: The image build is shorter
- **WHEN** the smoke check runs in CI on a pull request that changes Java code
- **THEN** its image-build phase takes measurably less time than the roughly 2 minutes it took with one Gradle run per image
