#!/usr/bin/env bash
# Tests scripts/ci-changes.sh: for each kind of change, the checks it says a run needs.
# Each case builds a throwaway git repository, commits a base and a head, and compares the
# script's code, gradle and smoke outputs with the expected ones. Exits non-zero on the first
# wrong answer and names the case. Bash 3.2-safe, so it also runs on macOS.
#
# Usage: scripts/ci-changes-test.sh
set -euo pipefail

script="$(cd "$(dirname "$0")" && pwd)/ci-changes.sh"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
cases=0

fail() {
    echo "FAIL: $1" >&2
    exit 1
}

# A new repository with one committed file in each area, so later commits can change or move them.
new_repo() {
    repo="$work/repo$cases"
    mkdir -p "$repo"
    cd "$repo"
    git init -q -b main
    git config user.name "ci-changes test"
    git config user.email "ci-changes-test@example.invalid"
    git config commit.gpgsign false
    mkdir -p docs ingester/src web/src web/nginx scripts
    echo base >docs/guide.md
    echo base >ingester/src/A.java
    echo base >web/src/App.tsx
    echo base >web/nginx/default.conf.template
    git add -A
    git commit -qm base
    base=$(git rev-parse HEAD)
}

# Writes each named file (creating folders) and commits them as the head.
commit_files() {
    local file
    for file in "$@"; do
        mkdir -p "$(dirname "$file")"
        echo "change $cases" >>"$file"
    done
    git add -A
    git commit -qm head
    head=$(git rev-parse HEAD)
}

# Runs the script and checks its three outputs, and that it writes the same three lines to GITHUB_OUTPUT.
expect() {
    local name="$1" want_code="$2" want_gradle="$3" want_smoke="$4" from="$5" to="${6:-}"
    local output_file="$work/github_output$cases" got want
    : >"$output_file"
    if [[ -n "$to" ]]; then
        got=$(GITHUB_OUTPUT="$output_file" "$script" "$from" "$to" 2>/dev/null) || fail "$name: script exited non-zero"
    else
        got=$(GITHUB_OUTPUT="$output_file" "$script" "$from" 2>/dev/null) || fail "$name: script exited non-zero"
    fi
    want=$(printf 'code=%s\ngradle=%s\nsmoke=%s' "$want_code" "$want_gradle" "$want_smoke")
    [[ "$got" == "$want" ]] || fail "$name: expected [$(echo $want)] but got [$(echo $got)]"
    [[ "$(cat "$output_file")" == "$want" ]] || fail "$name: GITHUB_OUTPUT holds [$(echo $(cat "$output_file"))]"
    cases=$((cases + 1))
    echo "ok: $name"
}

# Each case: a fresh repository, one head commit, then the expected code, gradle and smoke.
change() {
    local name="$1" code="$2" gradle="$3" smoke="$4"
    shift 4
    new_repo
    commit_files "$@"
    expect "$name" "$code" "$gradle" "$smoke" "$base" "$head"
}

# Documentation and agent tooling only.
change "docs only" false false false docs/guide.md openspec/specs/x/spec.md README.md CLAUDE.md .gitignore \
    .claude/skills/x/SKILL.md .agents/x.md prototypes/x.html

# Web app source only, with and without documentation.
change "web source only" true false false web/src/App.tsx
change "web source and lint, type and test config" true false false \
    web/src/new/Thing.test.tsx web/scripts/check.mjs web/eslint.config.js web/tsconfig.json web/tsconfig.node.json
change "web source and docs" true false false web/src/App.tsx docs/guide.md
change "web source with a non-ASCII name" true false false "web/src/café.tsx"
change "docs with a non-ASCII name" false false false "docs/café.md"

# Web files that change what the web container builds or serves: smoke runs, Gradle doesn't.
for file in web/nginx/default.conf.template web/package.json web/package-lock.json web/vite.config.ts \
    web/index.html web/.nvmrc web/.dockerignore web/.npmrc web/public/favicon.svg; do
    change "web runtime: $file" true false true "$file"
done
change "web runtime and web source" true false true web/src/App.tsx web/package.json

# The web image definition and the Compose file sit outside web/, so everything runs.
change "web image definition" true true true docker/web.Dockerfile
change "compose file" true true true compose.yaml

# Backend, build and CI files run everything, even alongside documentation or web source.
for file in ingester/src/A.java answering/answering-app/build.gradle.kts gradle/libs.versions.toml \
    gradle.properties settings.gradle.kts scripts/ci-changes.sh scripts/compose-smoke.sh \
    .github/workflows/ci.yml ingester/src/main/java/README.md docker/app.Dockerfile; do
    change "backend: $file" true true true "$file"
done
change "backend with docs and web source" true true true docs/guide.md web/src/App.tsx ingester/src/A.java

# A moved file counts at its old path too.
new_repo
git mv ingester/src/A.java docs/A.java
git commit -qm head
expect "source moved into docs" true true true "$base" "$(git rev-parse HEAD)"

new_repo
git mv ingester/src/A.java web/src/A.java
git commit -qm head
expect "source moved into web source" true true true "$base" "$(git rev-parse HEAD)"

new_repo
git mv web/nginx/default.conf.template web/src/default.conf.template
git commit -qm head
expect "web runtime moved into web source" true false true "$base" "$(git rev-parse HEAD)"

# A deleted source file runs everything.
new_repo
git rm -q ingester/src/A.java
git commit -qm head
expect "source deleted" true true true "$base" "$(git rev-parse HEAD)"

# The base branch moved on past the merge base: only the head side's changes count.
new_repo
git checkout -q -b topic
commit_files docs/guide.md
git checkout -q main
commit_files ingester/src/A.java
expect "base moved past the merge base" false false false "$(git rev-parse main)" "$(git rev-parse topic)"

# Any doubt runs everything.
new_repo
commit_files docs/guide.md
expect "empty base" true true true "" "$head"
expect "all-zero base" true true true "0000000000000000000000000000000000000000" "$head"
expect "unknown base" true true true "1234567890abcdef1234567890abcdef12345678" "$head"
expect "no changed files" true true true "$head" "$head"
expect "head defaults to HEAD" false false false "$base"

echo "All $cases ci-changes cases passed."
