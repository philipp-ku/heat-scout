# ADR-0001: Claude Code GitHub Action and docs-only CI

- **Status:** Proposed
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
2. Option 1, plus automatic Claude review on every pull request
3. No GitHub automation; work only in local or cloud Claude Code sessions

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

### Option 2: option 1 plus automatic review on every pull request

- Pro: every pull request gets a `reviewer`-style review without asking.
- Con: costs a run per push, also for docs-only changes.
- Con: duplicates the `reviewer` agent step, which the process already runs.
- Can be added later as its own workflow without changing this decision.

### Option 3: no GitHub automation

- Pro: nothing to set up or secure.
- Con: does not meet the goal of starting work from an issue.

## Decision

Chosen option: "Option 1", because it meets the goal with the least setup
and keeps cost on demand.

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
- **Branch names:** branches created by the action follow
  `claude/<issue-number>-<short-description>` (action template
  `{{prefix}}{{entityNumber}}-{{description}}`). This **deviates** from the
  `CLAUDE.md` rule `<type>/<issue-number>-<short-description>`, because the
  type (`feat`, `fix`, …) is not known when the action creates the branch.
  The `claude/` prefix also makes agent branches easy to recognise.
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
- Negative: each `@claude` run costs subscription quota or API credit.
- Negative: deviation from the branch naming rule for agent branches.
- Negative: workflow files must be changed by hand, not by Claude on GitHub.
- Follow-up work:
  - Developer installs the Claude GitHub App and adds one auth secret.
  - Once this ADR is accepted, add a note on agent branch names to
    `CLAUDE.md`.
  - Proposed, not decided: a story-format check in CI that validates
    `docs/requirements/E*.md` against the format in `CLAUDE.md` (IDs,
    fields, Given/When/Then). It needs a script and so a language choice;
    decide together with or after Q-002.
  - Once the tech stack is decided (Q-002), extend CI with build, test and
    lint jobs in a new ADR or as part of the stack ADR.
  - Option 2 (automatic review) can be revisited later.
