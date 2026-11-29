#!/usr/bin/env bash
# Decides whether a CI run needs the build, the Compose smoke check and the evaluation suite.
# Prints code=false only when every changed file is documentation or agent tooling, which no
# build step reads. Any doubt (no base commit, a failed diff) prints code=true.
#
# Usage: scripts/ci-changes.sh <base> [<head>]
#   pull request: base = the PR's base commit, compared from the merge base (base...head)
#   push:         base = the commit before the push (github.event.before)
set -uo pipefail

base="${1:-}"
head="${2:-HEAD}"

decide() {
    echo "code=$1"
    if [[ -n "${GITHUB_OUTPUT:-}" ]]; then
        echo "code=$1" >>"$GITHUB_OUTPUT"
    fi
    exit 0
}

# A new branch pushes with an all-zero "before"; a first run may have no base at all.
if [[ -z "$base" || "$base" =~ ^0+$ ]]; then
    echo "No base commit: running everything." >&2
    decide true
fi

if ! changed=$(git diff --name-only "$base...$head" 2>/dev/null); then
    echo "Cannot diff $base...$head: running everything." >&2
    decide true
fi

if [[ -z "$changed" ]]; then
    echo "No changed files: running everything." >&2
    decide true
fi

is_doc_only() {
    case "$1" in
        docs/* | openspec/* | prototypes/* | .claude/* | .agents/*) return 0 ;;
        */*) return 1 ;;          # any other folder, including Markdown under src/
        *.md | .gitignore) return 0 ;; # root Markdown (README, CLAUDE, CONTEXT) and the ignore file
        *) return 1 ;;
    esac
}

while IFS= read -r file; do
    if ! is_doc_only "$file"; then
        echo "Code change: $file" >&2
        decide true
    fi
done <<<"$changed"

echo "Only documentation changed: skipping build, smoke check and evaluation." >&2
decide false
