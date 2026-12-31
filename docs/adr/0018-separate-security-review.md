# ADR-0018: Separate security review with private reporting of live findings

- **Status:** Accepted
- **Date:** 2026-12-31
- **Deciders:** Philipp
- **Related:** #209, ADR-0001, ADR-0009, NFR-001, NFR-002, NFR-012

## Context

The reviewer agent checks every pull request after CI has passed (ADR-0001,
ADR-0009). Security is one of eight topics on its list. Before the app goes
online, the developer wants a security review by an agent of its own that
judges a change in the context of the whole application and leaves its own
comment with a clear result.

Constraints:

- The repository is public. Pull request comments, issues, artifacts and
  workflow logs can be read by everyone. A description of a vulnerability that
  is already on `main` would tell attackers about it before it is fixed.
- The automatic `GITHUB_TOKEN` of a workflow has no permission for repository
  security advisories.
- `claude-code-action` runs only if the calling workflow file is identical to
  the one on the default branch.
- Each review uses quota of the Claude subscription.

## Decision drivers

- An independent security verdict that says whether a pull request may be merged
- No public details about vulnerabilities on `main`
- A review that failed or returned nonsense never looks like an approval
- Few secrets, each with the smallest possible permission
- Low operating effort for one developer

## Considered options

1. Extend the security section of the existing reviewer agent
2. A separate agent that posts its own comment through the action
3. A separate agent that returns structured data, published by a script

### Option 1: extend the existing reviewer

- Pro: no additional run and no new workflow.
- Con: security stays one topic among many, without its own verdict.
- Con: live vulnerabilities would be described in a public comment.

### Option 2: separate agent that posts its own comment

- Pro: same technique as the existing review.
- Con: only the prompt keeps the agent from publishing a live vulnerability.
- Con: the agent would need the token for private reports itself, while it
  reads text that others may have written.

### Option 3: separate agent with structured result and publishing script

- Pro: the script publishes only the public fields and handles live findings
  separately. This can be tested without Claude.
- Pro: the agent has read access only and never gets the token.
- Con: one more script and one more repository secret to maintain.

## Decision

Chosen option: "Option 3", because it separates public from private findings by
structure and not only by instruction.

Details:

- **Agent and trigger:** `.claude/agents/security-reviewer.md` defines the
  review. A reusable workflow runs it from `ci.yml` under the same conditions
  as the existing review (all applicable CI jobs passed, no draft) and parallel
  to it. The agent decides whether a change is security-relevant; there is no
  list of paths.
- **Results:** exactly one of the first three per pull request. "Security
  alert" is added to it when it applies.

  | Result | Meaning | Job |
  | --- | --- | --- |
  | Not relevant | The change does not affect security | green |
  | Approved | Reviewed, only findings of severity Low or none | green |
  | Fix before merge | The change adds a finding of severity Medium or higher | red |
  | Security alert | A vulnerability already exists on `main` | unchanged |

- **Severity:** each finding is rated Low, Medium, High or Critical. These are
  the names of the CVSS rating scale and the values of GitHub advisories. The
  agent estimates the severity and does not calculate a CVSS score. The script
  derives "Fix before merge" from the severities, even if the agent approves.
- **What counts as live:** everything on `main`, also before the first
  deployment, so that the rule does not change with the launch.
- **Private reports:** the script creates one draft repository security
  advisory per live finding, and none if an open draft for the same finding
  exists. The public comment only says "Security alert: details reported
  privately", without type, location or severity.
- **Log:** findings are passed through a file on the runner. They are never
  passed as an environment variable of a step or as an artifact, because both
  are public. Error messages of the script contain no findings.
- **Token:** the secret `SECURITY_ADVISORY_TOKEN` is a fine-grained personal
  access token for this repository with the single permission "Repository
  security advisories: write". Only the publishing step receives it.
- **Failure:** a missing or invalid result, a missing token or a rejected report
  makes the job fail with a neutral message. No approval is posted.
- **Other agents:** no agent describes a vulnerability on `main` in a comment,
  issue, commit message or branch name.

This adds to ADR-0001 and ADR-0009, which stay accepted. The existing review is
unchanged except for the rule about live vulnerabilities.

## Consequences

- Positive: every pull request has a visible security result of its own.
- Positive: details of live vulnerabilities are visible only to people with
  access to the advisory.
- Negative: the public comment reveals that some vulnerability exists. This is
  accepted, so that the alert is not missed.
- Negative: the separation relies on the agent classifying a finding correctly
  as new or live. If in doubt, it has to classify it as live.
- Negative: a second review per push uses additional subscription quota.
- Negative: the token expires and has to be renewed by the developer.
- Negative: CI does not run in the private fork of an advisory, so the tests of
  such a fix have to run locally.
- Negative: pull requests that change the review workflows cannot be reviewed
  by them. The agent is then run by hand and follows the same rules.
- Follow-up work: the developer creates the token. After the merge, a test pull
  request with a deliberate vulnerability checks the whole path.
