#!/usr/bin/env bash
# Decides which CI checks a push or pull request needs, from the files it changes. Prints three outputs:
#   code=false    every changed file is documentation or agent tooling, which no build step reads:
#                 the build check, the Compose smoke check and the evaluation suite are all skipped.
#   gradle=false  every changed file is documentation or under web/: the build check runs only its web
#                 steps, and the evaluation suite is skipped (owner decision, #51).
#   smoke=false   every changed file is documentation or web app source (web/src, web/scripts and the
#                 lint, TypeScript and test config): the Compose smoke check is skipped too (owner decision, #51).
# Any other web file changes what the web container builds or serves, so it still runs the smoke check.
# Any doubt (no base commit, a failed diff, no changed files) prints true for all three.
# scripts/ci-changes-test.sh tests every rule here.
#
# Usage: scripts/ci-changes.sh <base> [<head>]
#   pull request: base = the PR's base commit, compared from the merge base (base...head)
#   push:         base = the commit before the push (github.event.before)
set -uo pipefail

base="${1:-}"
head="${2:-HEAD}"

decide() {
    local lines
    lines=$(printf 'code=%s\ngradle=%s\nsmoke=%s' "$1" "$2" "$3")
    echo "$lines"
    if [[ -n "${GITHUB_OUTPUT:-}" ]]; then
        echo "$lines" >>"$GITHUB_OUTPUT"
    fi
    exit 0
}

# A new branch pushes with an all-zero "before"; a first run may have no base at all.
if [[ -z "$base" || "$base" =~ ^0+$ ]]; then
    echo "No base commit: running everything." >&2
    decide true true true
fi

# --no-renames lists a moved file at its old path too, so moving source into docs/ still counts as a source change.
# core.quotePath=false prints a non-ASCII path as itself, not as a quoted escape that no rule would match.
if ! changed=$(git -c core.quotePath=false diff --name-only --no-renames "$base...$head" 2>/dev/null); then
    echo "Cannot diff $base...$head: running everything." >&2
    decide true true true
fi

if [[ -z "$changed" ]]; then
    echo "No changed files: running everything." >&2
    decide true true true
fi

is_doc_only() {
    case "$1" in
        docs/* | openspec/* | prototypes/* | .claude/* | .agents/*) return 0 ;;
        */*) return 1 ;;               # any other folder, including Markdown under src/
        *.md | .gitignore) return 0 ;; # root Markdown (README, CLAUDE, CONTEXT) and the ignore file
        *) return 1 ;;
    esac
}

# Web app source and its lint, TypeScript and test config: none of it changes what the container serves
# beyond the bundle the build check already builds and tests.
is_web_source() {
    case "$1" in
        web/src/* | web/scripts/* | web/eslint.config.js | web/tsconfig*.json) return 0 ;;
        *) return 1 ;;
    esac
}

code=false
gradle=false
smoke=false
while IFS= read -r file; do
    is_doc_only "$file" && continue
    code=true
    if [[ "$file" != web/* ]]; then
        echo "Change outside web/: $file" >&2
        decide true true true
    fi
    if ! is_web_source "$file"; then
        echo "Web runtime change: $file" >&2
        smoke=true
    fi
done <<<"$changed"

echo "Needed: code=$code gradle=$gradle smoke=$smoke." >&2
decide "$code" "$gradle" "$smoke"
