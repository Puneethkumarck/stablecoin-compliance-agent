---
name: ticket-loop
description: Work through the ticket frontier unattended, taking each ticket from pick to merged on main, until no ticket is left.
disable-model-invocation: true
---

# Ticket loop

The owner typed this to hand over the dev flow. You run `docs/agents/dev-flow.md` steps 1–7 for each ticket, and you also merge, so each ticket ends **merged** or **parked**. Read `dev-flow.md`, `CLAUDE.md` and `docs/agents/learning.md` once at the start. This file only lists where the unattended run differs from them.

The owner is away. Decide anything the docs already settle. **Park** anything that needs the owner (see Parking). A question to the owner is a parked ticket, never a prompt.

## The loop

Repeat until step 1 finds nothing, then report (see Report).

### 1. Resume, else pick

`R=$(gh repo view --json nameWithOwner -q .nameWithOwner)`

1. **Resume.** In-flight work comes first: a non-draft open PR of yours on a `feature/<n>-*` branch (a draft is parked), an active `openspec/changes/<n>-*` folder (anything outside `archive/`), or an open ticket assigned to you. Check out its branch and continue from the first gate below that isn't met yet.
2. **Pick.** If nothing is in flight, the **frontier** is every open sub-issue of an open `epic`, taking the epics in number order and the tickets in sub-issue order, where the ticket:
   - is labelled `ready-for-agent`,
   - has `issue_dependencies_summary.blocked_by == 0`, and
   - has no assignee.

   ```bash
   gh api "repos/$R/issues/<epic>/sub_issues" --jq '.[] | select(.state=="open" and .assignees==[] and .issue_dependencies_summary.blocked_by==0 and (.labels|map(.name)|index("ready-for-agent"))) | .number'
   ```

   Take the first ticket. Leave tickets labelled `needs-triage`, `needs-info` or `ready-for-human`, the epics, and PRs you didn't open for the owner.

**Done when:** one ticket is claimed and its branch is checked out from a freshly fetched `origin/main` (dev-flow steps 1–2), or the frontier is empty.

### 2. Propose and review the proposal

Run `/openspec-propose <n>-<slug>` (dev-flow step 3). The **independent review agent** stands in for the owner's approval (step 4). Spawn a general-purpose agent and give it:

- the change folder path,
- the ticket and epic numbers, and
- the docs to check against (the ADRs, `docs/design/system-design.md`, `docs/standards/README.md`, `CONTEXT.md`, `openspec/config.yaml`).

Give it the files, not your conclusions. Ask it to report each finding with its source line, and to label as **owner-level** any finding that would contradict or change an ADR, the PRD or the system design.

- Apply every verified finding with `/openspec-update-change`.
- If any finding is owner-level, park the ticket.
- Decide the remaining design points that the ticket left open (the ones `design.md` flags for the owner), and record each with its reason in `design.md`.
- Commit the change folder.

**Done when:** `openspec validate <n>-<slug> --strict` passes, no owner-level finding is open, and the change folder is committed.

### 3. Apply

Run `/openspec-apply-change <n>-<slug>` (dev-flow step 5).

**Done when:** every box in `tasks.md` is checked, `./gradlew build` is green, and the work is committed.

### 4. Pull request

Run `/create-pr` (dev-flow step 6). In its body, add a section `## Decided without the owner` that lists each design point you decided in step 2, so the owner can audit them later.

Wait for CI in the background with `gh pr checks <pr> --watch --required`, which re-invokes you when it exits; don't poll. On a red check, diagnose and fix it, push, and wait again.

**Done when:** the PR is open with all three required checks green on its head commit.

### 5. Review the code

Spawn a second independent review agent. Give it:

- the PR number,
- `git diff origin/main...HEAD`,
- the ticket, and
- the same docs as in step 2.

Ask for correctness, spec and standards findings, each with file:line. Fix the verified findings, push, and wait for CI again. Owner-level findings park the ticket.

**Done when:** no verified finding is open and CI is green on the new head.

### 6. Learnings, then archive

1. Add the ticket's lessons to `docs/agents/learning.md` (following the rules at its top) and commit them.
2. Then run `/openspec-archive-change <n>-<slug>` (dev-flow step 7). The archive must be the **last commit** on the branch.
3. Push.

**Done when:** the archive commit is the branch head on the remote.

### 7. Merge

The **merge gate** is the skill's own check. Branch protection doesn't enforce it, because `enforce_admins` is off. Every item must hold:

- `gh pr view <pr> --json headRefOid,mergeable,statusCheckRollup` shows `mergeable: MERGEABLE`.
- `build`, `compose-smoke` and `evaluationTest` each concluded `SUCCESS` on the current `headRefOid`. A check from an earlier commit, or a missing check right after a push, does not count. Wait for it.
- A `SKIPPED` check counts only when the whole PR diff is documentation, per `scripts/ci-changes.sh`.

When the gate holds:

1. Run `gh pr merge <pr> --merge --delete-branch`. Never pass `--admin`.
2. Confirm that `gh issue view <n> --json state` is `CLOSED`.
3. Run `git checkout main && git pull --ff-only`.

If `mergeable` is `CONFLICTING`, merge `origin/main` into the branch, resolve the conflicts, keep the archive commit last by re-archiving if needed, and run the gate again.

**Done when:** the PR is merged, the ticket is closed and local `main` is at `origin/main`. Then go back to step 1.

## Parking

Park a ticket when:

- a finding is owner-level,
- a step's criterion still fails after **three** fix attempts, or
- the work needs a credential, permission or tool you don't have.

To park:

1. Push the branch, and mark the PR as a draft if one exists.
2. Comment on the ticket with what blocks it and what the owner must decide.
3. Run `gh issue edit <n> --remove-label ready-for-agent --add-label ready-for-human --remove-assignee @me`.
4. Return to step 1.

A ticket blocked by a parked one simply drops off the frontier.

## Report

When the frontier is empty, report:

- each ticket merged, with its PR,
- each ticket parked, with its reason,
- the design points decided without the owner, and
- what is left: tickets that need triage, and epics with no tickets yet. Those need `/triage`, `/to-spec` or `/to-tickets`, which only the owner can type.
