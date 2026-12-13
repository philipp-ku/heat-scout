# ADR-0009: Run the Claude review only after CI has passed

- **Status:** Accepted
- **Date:** 2026-12-13
- **Deciders:** Philipp
- **Related:** #18, ADR-0001, ADR-0007, #15

## Context

ADR-0001 runs the Claude review (`.github/workflows/claude-review.yml`) on
every pull request that is opened, updated, reopened or marked ready for
review. Since the monorepo was scaffolded (#11, ADR-0007), pull requests
also run the Backend, Frontend and Docs workflows, each only when its paths
change.

The review currently starts in parallel with CI. It cannot see CI results
yet, and when the build or tests fail it costs a run on code that will
change anyway.

Constraints:

- `claude-code-action` supports `track_progress` (the tracking comment that
  makes posting the review reliable, see #15) only on `pull_request` and
  issue events, not on `workflow_run`.
- The action runs only if the calling workflow file is identical to the one
  on the default branch.
- Path filters mean that a pull request triggers only some CI workflows.

## Decision drivers

- No review on red CI (cost, noise)
- The review sees the real CI results
- Exactly one review per commit, without races
- Keep the reliable tracking comment
- No extra billed runner time for waiting

## Considered options

1. One CI pipeline on `pull_request` that calls the existing workflows as
   reusable workflows and runs the review last with `needs`
2. A gate job in the review workflow that polls the other check runs on the
   head commit until they are complete
3. A review workflow triggered by `workflow_run` of Backend, Frontend and
   Docs

### Option 1: one pipeline with `needs`

- Pro: deterministic job graph, the review runs exactly once per commit and
  only after the applicable CI jobs.
- Pro: stays on `pull_request`, so `track_progress` keeps working.
- Pro: no polling and no extra runner time.
- Con: restructures the CI files; check names on pull requests change (for
  example `CI / Backend / build`).
- Con: path filtering moves from `on.pull_request.paths` into a job that
  detects changed areas.

### Option 2: gate job polling check runs

- Pro: smallest change.
- Con: the waiting job uses billed runner minutes for the whole CI
  duration.
- Con: race if another workflow registers its check runs late.

### Option 3: `workflow_run`

- Con: no `track_progress` on `workflow_run`, so posting falls back to
  `gh pr comment`, which was unreliable (#15).
- Con: several workflows finishing at the same time need de-duplication.

## Decision

Chosen option: "Option 1", because it is deterministic, keeps the reliable
tracking comment and needs no extra runner time.

Details:

- **`.github/workflows/ci.yml`** runs on `pull_request` (`opened`,
  `synchronize`, `reopened`, `ready_for_review`). Newer pushes cancel older
  runs of the same pull request.
- **Job `changes`** lists the pull request's files through the GitHub API
  and runs `.github/scripts/detect-changed-areas.sh`, which outputs
  `backend`, `frontend` and `docs` flags. The path lists are the same as the
  former `on.pull_request.paths` filters. A change to `ci.yml` or to the
  script sets all flags.
- **Jobs `backend`, `frontend`, `docs`** call `backend.yml`, `frontend.yml`
  and `docs.yml` through `workflow_call`, each only if its flag is set.
  These workflows keep their `push` trigger on `main` and no longer have
  their own `pull_request` trigger.
- **Job `review`** calls `claude-review.yml` through `workflow_call`. It
  `needs` all three CI jobs and runs only if none of them failed or was
  cancelled (skipped jobs are fine) and the pull request is not a draft.
  Marking a draft ready for review runs CI again and then the review.
- Everything else from ADR-0001 stays: read-only review, one tracking
  comment, `allowed_bots: claude[bot]`, skipped while no auth secret is
  set.

This refines the review trigger of ADR-0001; ADR-0001 stays accepted.

## Consequences

- Positive: no review on red CI; the review reads finished CI results.
- Positive: one run graph per commit shows CI and review together.
- Negative: with red CI there is no review at all until CI is fixed.
- Negative: check names change; branch protection rules that name the old
  checks must be updated.
- Negative: adding a new CI workflow means adding it to `ci.yml` and to the
  `needs` of the review job.
- Follow-up work: none.
