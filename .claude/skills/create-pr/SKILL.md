---
name: create-pr
description: Open a pull request with every GitHub sidebar field filled (reviewers, assignee, labels, project, milestone, linked ticket). Use whenever a branch is ready for a pull request, including step 6 of the OpenSpec dev flow.
---

# Create PR

A pull request here is complete only when **every sidebar field is filled** and the body follows the template below. Run the steps in order. Each step ends on its completion criterion.

## 1. Check the branch

- You are not on `main`, and the branch name is `<type>/<n>-<slug>`, where `<type>` is `feature`, `fix`, `docs` or `chore` and `<n>` is the ticket number.
- If no ticket exists (for example, a tooling change), create one first. Use `gh issue create`, labelled `ready-for-human` and with the milestone of the epic in progress, then rename the branch to carry its number. Every PR closes a ticket, so **Development** is never empty.
- The working tree is clean, and `./gradlew build` passes if a Gradle build exists. Fix a failing build before opening the PR, as CLAUDE.md requires.
- If the branch holds an OpenSpec change (`openspec/changes/<n>-<slug>/`), its `tasks.md` is fully checked and `openspec validate <n>-<slug> --strict` passes. The PR opens with the change still active. Don't archive it yet: it is archived after review, as the last commit on the branch (`docs/agents/dev-flow.md` step 7).

**Done when:** the branch is named for an existing open ticket, the build is green, and the branch is pushed with `git push -u origin HEAD`.

## 2. Work out the fields

Read the ticket with `gh issue view <n> --json title,milestone,labels`, and get the changed paths with `git diff --name-only origin/main...HEAD`.

| Field | Value |
|---|---|
| **Title** | The ticket title, for example `E1: Gradle build and CI` |
| **Assignee** | `@me` |
| **Reviewers** | `@copilot`, plus any other collaborator listed by `gh api repos/{owner}/{repo}/collaborators` who isn't the author. GitHub never lets the author review their own PR |
| **Labels** | One **type** label from the branch prefix: `feature` → `enhancement`, `fix` → `bug`, `docs` → `documentation`, `chore` → `chore`. Then every **area** label whose paths changed: `ingester*/` → `area:ingester`; `answering*/` → `area:answering`; `web/` → `area:web`; Gradle files, `.github/`, Compose files, `.claude/`, `.agents/` → `area:build`; `docs/`, `openspec/`, `*.md` → `area:docs`. Leave out triage labels (`ready-for-agent` and the rest), which belong to issues |
| **Project** | `Stablecoin Compliance Agent` |
| **Milestone** | The ticket's milestone (one per epic, for example `E1: Walking skeleton`) |
| **Development** | `Closes #<n>` in the body links the ticket and closes it on merge |

**Done when:** every row has a concrete value.

## 3. Write the body

```markdown
## Why
<the problem from the ticket, in two or three sentences, in CONTEXT.md terms>

## What changes
<bullets: observable behaviour first, then notable implementation decisions; name ADRs and system-design sections relied on>

## How it was tested
<test tiers run and what they prove; CI checks expected to pass>

## OpenSpec change
<`openspec/changes/<n>-<slug>/` and the living specs its deltas add or modify, noting that it is archived to `openspec/changes/archive/` as the last commit after review; or "None (tooling change)">

## Not in this change
<scope deliberately left out, with the ticket or epic that owns it>

Closes #<n>
Part of #<epic>

🤖 Generated with [Claude Code](https://claude.com/claude-code)
```

Write the body to a file in the scratchpad.

**Done when:** every section is filled with content specific to this change, and `Closes #<n>` is present.

## 4. Create the PR

```bash
gh pr create --base main --title "<title>" --body-file <file> \
  --assignee @me --label "<type>,<area>,..." \
  --milestone "<milestone>" --project "Stablecoin Compliance Agent"
gh pr edit <pr> --add-reviewer @copilot   # plus any other collaborator
```

If `--project` fails with a missing-scope error, ask the user to run `! gh auth refresh -h github.com -s project` (the host flag is required when it runs from here), then retry. Don't drop the field.

**Done when:** `gh pr create` printed the PR URL.

## 5. Verify every field

```bash
gh pr view <pr> --json title,assignees,labels,milestone,projectItems,closingIssuesReferences,reviewRequests,latestReviews
```

Check that each of these is non-empty: `assignees`, `labels`, `milestone`, `projectItems` and `closingIssuesReferences`, plus either `reviewRequests` or `latestReviews`.

If the Copilot request leaves both reviewer fields empty, Copilot code review isn't enabled for this account. Say so, and report Reviewers as the one field that can't be filled. Don't invent a reviewer.

**Done when:** every field is confirmed filled, or the user has been told exactly which one isn't and why. Report the PR URL with the filled values.

If the PR changes something a user or the business would notice (not only tooling, docs or enabling work) and the `illustrated-feature-guide` skill is available, end the report with a one-line offer of an illustrated PM summary of the PR, using that skill's PR-summary mode. Write the summary only if the user accepts.
