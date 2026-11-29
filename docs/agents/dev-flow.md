# Development flow: OpenSpec per ticket

Planning lives in GitHub Issues (see `issue-tracker.md`). Each epic is an issue labelled `epic`, and each ticket is a sub-issue with native blocked-by links. Building a ticket uses [OpenSpec](https://openspec.dev/) (v2.2, project-scoped skills in `.claude/skills/openspec-*`). It replaces `/implement`.

**One OpenSpec change per ticket, never per epic.**

## Per ticket

1. **Pick from the frontier.** Choose an open `ready-for-agent` ticket with no open blockers, then claim it with `gh issue edit <n> --add-assignee @me`.
2. **Branch.** Create `feature/<n>-<slug>` from an up-to-date `main`. The slug is the kebab-case ticket title without the epic prefix, for example `feature/2-gradle-build-and-ci`.
3. **Propose.** Run `/openspec-propose <n>-<slug>` and point it at the ticket (`gh issue view <n> --comments`) and its parent epic. It writes `openspec/changes/<n>-<slug>/`, which holds `proposal.md`, the spec deltas, `design.md` and `tasks.md`. `openspec/config.yaml` holds the project rules it applies.
4. **Review the proposal.** A separate review agent checks the change against the ticket, the ADRs, the system design and the standards. It must be given the files, not our conclusions. The owner then approves it, and corrections go in through `/openspec-update-change`. Commit the approved change folder.
5. **Apply.** Run `/openspec-apply-change <n>-<slug>`. It works through `tasks.md` on the feature branch, test-first, and commits as it goes.
6. **Pull request.** Run `/create-pr`. It fills every sidebar field (reviewers, assignee, labels, project, milestone and the linked ticket) and writes the body, including `Closes #<n>`. CI must pass `build`, the Compose smoke check and `evaluationTest`. A documentation-only pull request reports all three as skipped. One that changes only documentation and `web/` runs `build`'s web steps but not `./gradlew build`, and skips `evaluationTest`; if its web changes are all web app source, it skips the smoke check too (`scripts/ci-changes.sh`).
7. **Archive.** Once review is done, run `/openspec-archive-change <n>-<slug>` as the last commit on the branch. This merges the spec deltas into `openspec/specs/`, so `main` receives the code and the updated living specs together. Merging the PR then closes the ticket.

## Unattended mode

The owner can type `/ticket-loop` (`.claude/skills/ticket-loop/SKILL.md`) to run steps 1–7 for every frontier ticket and merge each PR without them. Three things change:

- **Step 4:** an independent review agent replaces the owner's approval.
- **Between steps 6 and 7:** a fresh review agent reviews the code, with none of the session's context. Its findings are fixed or rejected with evidence, and each disposition is recorded on the PR. The fixes then get a new fresh review, until a round finds no blocker or should-fix.
- **After step 7:** the loop merges once `build`, `compose-smoke` and `evaluationTest` pass on the archive commit.

A ticket that needs an owner decision (a change to an ADR, the PRD or the system design) is parked as `ready-for-human` rather than decided. The loop stops when the frontier is empty.

## Where things live

| What | Where |
|---|---|
| Roadmap, epics, tickets, blocking order | GitHub Issues |
| Scope and acceptance criteria for one ticket | The ticket issue body |
| How a ticket will be built | `openspec/changes/<n>-<slug>/` (moved to `openspec/changes/archive/` after archiving) |
| What the system does now (living specs) | `openspec/specs/<deployable-or-contract>/<capability>/spec.md` |
| Why the product works this way | `docs/adr/`, `docs/PRD.md`, `docs/design/system-design.md` |

The living specs describe observable behaviour. They don't replace the PRD, the ADRs or the system design, and they must agree with them. If a change contradicts one of those docs, the change also updates that doc.

## Still used

- `/to-spec` to fill in an epic outline issue
- `/to-tickets <epic#>` to cut tickets
- `/triage`
- `/tdd` and `/diagnosing-bugs` while applying a change
