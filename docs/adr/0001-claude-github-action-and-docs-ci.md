# ADR-0001: Claude Code GitHub Action and docs-only CI

- **Status:** Accepted
- **Date:** 2026-12-12
- **Deciders:** Philipp
- **Related:** #4, Q-002 (tech stack)

## Context

HeatScout is a side project of a single developer. Work should be startable
from GitHub: the developer writes `@claude …` in an issue or pull request and
Claude Code works on it there, following `CLAUDE.md`. Pull requests should be
checked automatically.

Constraints:

- The tech stack is not decided (Q-002), so there is no application code to
  build, test or lint. CI can only check documentation for now.
- `CLAUDE.md` requires a confirmed plan (including tests) before any
  implementation, TDD via the `test-writer` and `implementer` agents, and an
  accepted ADR before architectural changes.
- The repository is private. Only the developer has write access.
- Running Claude costs money per run (API usage or subscription quota).

This decision adds infrastructure (GitHub Actions, a third-party action, a
GitHub App and secrets) and a cross-cutting working mode, so it needs an ADR.

## Decision drivers

- Low setup and operating effort for one developer
- The process rules in `CLAUDE.md` must hold for runs on GitHub as well
- No build tooling or language choice before Q-002 is decided
- Secrets and permissions kept to the minimum
- Easy to remove or replace

## Considered options

1. Official `anthropics/claude-code-action@v1`, triggered by `@claude`, with a
   docs-only CI workflow
2. Option 1, plus an automatic review of every pull request by the
   `reviewer` agent
3. Option 2, with separate workflows per agent (test-writer, implementer,
   reviewer)
4. No GitHub automation; work only in local or cloud Claude Code sessions

### Option 1: `claude-code-action` on `@claude` plus docs-only CI

- Pro: official action, maintained by Anthropic; setup is one GitHub App and
  one secret.
- Pro: only users with write access can trigger it (checked by the action),
  forks are skipped by default.
- Pro: Claude Code reads `CLAUDE.md` and `.claude/agents/` from the
  repository, so the existing rules and agents apply.
- Pro: runs only on demand, so cost is controlled by the developer.
- Con: the GitHub App cannot change files under `.github/workflows/`; such
  changes stay manual.
- Con: by default the action pushes a branch and posts a link to open a pull
  request instead of opening one. Allowing `gh pr create` changes this.

### Option 2: option 1 plus automatic review by the `reviewer` agent

- Pro: every pull request gets the review step of the process without
  asking, also pull requests that Claude opened on GitHub.
- Pro: the review runs in its own session, independent of the session that
  wrote the code.
- Con: costs a run per push to a non-draft pull request, also for
  docs-only changes.

### Option 3: separate workflows per agent

- Pro: each step is visible as its own workflow.
- Con: test-writer and implementer run in sequence with developer
  approvals in between, which a single `@claude` workflow already supports
  through the agents in `.claude/agents/`. Separate workflows would
  duplicate configuration without adding control.

### Option 4: no GitHub automation

- Pro: nothing to set up or secure.
- Con: does not meet the goal of starting work from an issue.

## Decision

Chosen option: "Option 2", because it meets the goal with little setup,
keeps implementation runs on demand, and makes the review step of the
process automatic and independent.

Details:

- **Workflow `.github/workflows/claude.yml`:** runs
  `anthropics/claude-code-action@v1` on issue comments, pull request review
  comments, reviews and new or assigned issues that contain `@claude`.
  Default permission mode of the action (auto mode).
- **Authentication:** the workflow passes both `CLAUDE_CODE_OAUTH_TOKEN`
  (Claude Pro or Max subscription, created with `claude setup-token`) and
  `ANTHROPIC_API_KEY` (Console API key). The developer sets one of the two
  secrets. Recommended for a side project: the OAuth token, because usage is
  covered by the subscription.
- **Process rules on GitHub:** an appended system prompt tells Claude to
  follow `CLAUDE.md`, to write everything on GitHub in English, and to
  enforce the planning gate: on an issue without an explicitly confirmed
  plan, Claude posts a plan with the planned tests and stops. It implements
  only after the developer confirms the plan in a comment. Architectural
  changes still need an accepted ADR first.
- **Pull requests:** Claude may open pull requests with `gh pr create`, using
  the repository's pull request template. It never merges. Pull requests
  opened with the Claude GitHub App token trigger CI, unlike those opened
  with the default `GITHUB_TOKEN`.
- **Branch names:** branches created by the action follow the
  `CLAUDE.md` rule `<type>/<issue-number>-<short-description>`. A workflow
  step reads the issue's type label (`feat`, `fix`, `docs`, `refactor`,
  `test`, `chore`) and passes it to the action's `branch_name_template`
  (`<type>/{{entityNumber}}-{{description}}`; the description is the first
  five words of the issue title in kebab-case). The type labels exist in
  the repository; the feature request form sets `feat`. When Claude posts
  a plan, it adds the type label if the issue has none. Without a type
  label the branch gets the placeholder type `untyped`, and Claude does not
  commit on it but asks for the label.
- **One branch per ticket:** the action computes a new branch name on every
  run on an issue and falls back to its default name
  (`claude/issue-<n>-<timestamp>`) if the name already exists. So Claude
  opens a draft pull request after the test-writer step, and later requests
  (for example "@claude implement") are made on that pull request, whose
  branch the action reuses.
- **TDD steps on GitHub:** the same `@claude` workflow runs the
  `test-writer` and `implementer` agents when the developer asks for them
  (for example "@claude write the tests", then "@claude implement" on the
  draft pull request), with the developer's approval between the steps.
- **Review workflow `.github/workflows/claude-review.yml`:** runs on every
  pull request that is opened, updated, reopened or marked ready for review
  (drafts are skipped). Claude acts as described in
  `.claude/agents/reviewer.md` and posts one comment with findings grouped
  as Critical, Important and Note and a recommendation (Approve, Approve
  with changes, Request changes). It has read-only repository access and
  may only run `gh pr view/diff/comment`, `gh issue view` and read-only git
  commands. Newer pushes cancel a running review. The step is skipped while
  no auth secret is set.
- **No review loop:** the review job cannot push (`contents: read`), so it
  never triggers itself. Its comments do not start the `@claude` workflow,
  because that workflow allows no bots and the review never writes
  `@claude`. Pushes by the `@claude` workflow to a pull request do trigger
  a new review, as intended.
- **Bot-authored pull requests:** the review workflow sets
  `allowed_bots: claude[bot]` so that pull requests opened by the Claude
  GitHub App are reviewed too. With `allowed_bots` set, the action keeps
  its stricter permission defaults instead of auto mode, and commands that
  run repository code are denied on bot-authored pull requests; the review
  does not need them.
- **Docs CI `.github/workflows/docs.yml`:** runs `markdownlint-cli2` through
  the `DavidAnson/markdownlint-cli2-action` on every pull request and on
  pushes to `main`, with the rules in `.markdownlint-cli2.yaml`. No build
  tooling is added to the repository.
- **Third-party actions** are referenced by major version tag (`@v1`, `@v7`,
  `@v25`) for now. Pinning to commit SHAs can follow when CI becomes
  security-relevant (deployments, secrets beyond the Claude token).

## Consequences

- Positive: work can be started from an issue or pull request; the process
  rules apply there too.
- Positive: documentation stays consistent; the story format is easier to
  parse for the planned issue-creation script.
- Negative: each `@claude` run and each review costs subscription quota or
  API credit; the review runs on every push to a non-draft pull request.
- Negative: issues need a type label before Claude can commit; later
  requests must be made on the pull request, not on the issue.
- Negative: workflow files must be changed by hand, not by Claude on GitHub.
- Follow-up work:
  - Developer installs the Claude GitHub App and adds one auth secret.
  - Proposed, not decided: a story-format check in CI that validates
    `docs/requirements/E*.md` against the format in `CLAUDE.md` (IDs,
    fields, Given/When/Then). It needs a script and so a language choice;
    decide together with or after Q-002.
  - Once the tech stack is decided (Q-002), extend CI with build, test and
    lint jobs in a new ADR or as part of the stack ADR.
  - Once tests exist, decide whether the review job may run the test suite
    (the reviewer agent asks for it); this needs the stack from Q-002.
