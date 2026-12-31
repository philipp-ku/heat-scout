#!/usr/bin/env bash
# Publishes the structured result of the security review of a pull request
# (ADR-0018, #209). The argument is the execution file of claude-code-action.
#
# - The result and the new findings go into one public comment per pull request.
# - Live findings (already on main) go only into private draft advisories; the
#   comment just says that something was reported.
# - A missing or invalid result, or a failed private report, never looks like an
#   approval: the comment then says "Review failed".
#
# Exits with 1 for "Fix before merge" and for every failure, otherwise with 0.
#
# The workflow log is public. Error output of jq and gh can quote findings, so it
# is always discarded, and findings are passed only through files and stdin.
#
# Environment: GITHUB_REPOSITORY, PR_NUMBER, HEAD_SHA, GH_TOKEN (comments) and
# SECURITY_ADVISORY_TOKEN (draft advisories, needed only for live findings).
set -euo pipefail

: "${GITHUB_REPOSITORY:?GITHUB_REPOSITORY must be set}"
: "${PR_NUMBER:?PR_NUMBER must be set}"
: "${HEAD_SHA:?HEAD_SHA must be set}"

readonly COMMENT_MARKER='<!-- security-review -->'
readonly FIX_BEFORE_MERGE='Fix before merge'

WORK_DIR="$(mktemp -d)"
readonly WORK_DIR
trap 'rm -rf "$WORK_DIR"' EXIT
readonly RESULT="$WORK_DIR/result.json"

# jq functions that the filters below share.
# shellcheck disable=SC2016 # the variables belong to jq
readonly JQ_FUNCTIONS='
  def new_findings: [.findings[] | select(.status == "new")];
  def live_findings: [.findings[] | select(.status == "live")];
  def must_be_fixed: new_findings | any(.severity != "Low");

  def replace($old; $new): split($old) | join($new);
  def single_line: gsub("[\r\n]+"; " ");
  # Agent text is data: no HTML, links, images, mentions or additional lines.
  # An invisible space after the @ prevents the mention.
  def as_text:
    single_line
    | replace("&"; "&amp;") | replace("<"; "&lt;") | replace(">"; "&gt;")
    | replace("\\"; "\\\\") | replace("["; "\\[") | replace("]"; "\\]")
    | replace("@"; "@\u200b");
'

# Writes the last result of the execution file $1 to RESULT, or fails if it is invalid.
extract_result() {
  # shellcheck disable=SC2016 # the backtick belongs to jq
  jq -es "$JQ_FUNCTIONS"'
    def is_text: type == "string" and length > 0;
    def is_one_of($values): . as $value | $values | any(. == $value);
    # "|", "<" and ">" could forge the marker of a draft advisory.
    def is_file: is_text and (test("[|<>`\r\n]") | not);
    def is_line: type == "number" and . >= 1 and . == floor;
    def is_cwe: type == "string" and test("\\ACWE-[0-9]+\\z");
    def is_finding:
      type == "object"
      and (.status | is_one_of(["new", "live"]))
      and (.severity | is_one_of(["Low", "Medium", "High", "Critical"]))
      and (.title | is_text) and (.impact | is_text) and (.fix | is_text)
      and (.file | is_file) and (.line | is_line) and (.cwe | is_cwe);
    def is_result:
      type == "object"
      and (.verdict | is_one_of(["not_relevant", "approved", "fix_before_merge"]))
      and (.reason | is_text)
      and (.findings | type == "array" and all(is_finding))
      and (.verdict != "fix_before_merge" or must_be_fixed);

    if length == 1 then .[0] else error("not one document") end
    | map(select(.type == "result")) | last
    | if .subtype == "success" and (.is_error | not) then .structured_output
      else error("failed run") end
    | if is_result then . else error("invalid result") end
  ' "$1" >"$RESULT" 2>/dev/null
}

displayed_result() {
  jq -r --arg fix_before_merge "$FIX_BEFORE_MERGE" "$JQ_FUNCTIONS"'
    if must_be_fixed then $fix_before_merge
    elif .verdict == "approved" or (new_findings | length > 0) then "Approved"
    else "Not relevant" end
  ' "$RESULT" 2>/dev/null
}

# --- private draft advisories ---

count_live_findings() {
  jq "$JQ_FUNCTIONS"'live_findings | length' "$RESULT" 2>/dev/null
}

advisory_api() {
  GH_TOKEN="$SECURITY_ADVISORY_TOKEN" gh api "$@" 2>/dev/null
}

# Prints one request per line for the live findings without a draft in the pages of the file $1.
# Findings with the same file and weakness share one draft that describes all of them.
new_advisory_requests() {
  jq -c --slurpfile pages "$1" --arg repo "$GITHUB_REPOSITORY" \
    --arg pull_request "https://github.com/$GITHUB_REPOSITORY/pull/$PR_NUMBER" "$JQ_FUNCTIONS"'
    def marker: "<!-- security-review: \(.file)|\(.cwe) -->";
    def severities: ["Low", "Medium", "High", "Critical"];
    def details:
      "**Location:** \(.file | as_text):\(.line)",
      "**Impact:** \(.impact | as_text)",
      "**Fix:** \(.fix | as_text)";
    [$pages[][] | .description // ""] as $drafts
    | live_findings | group_by(marker)[]
    | (.[0] | marker) as $marker
    | select($drafts | any(contains($marker)) | not)
    | {
        summary: (.[0].title | single_line),
        description: ([
          $marker,
          (.[] | details),
          "Found by the security review of \($pull_request)"
        ] | join("\n\n")),
        severity: (map(.severity) | max_by(. as $name | severities | index($name)) | ascii_downcase),
        cwe_ids: [.[0].cwe],
        vulnerabilities: [{package: {ecosystem: "other", name: $repo}}]
      }
  ' "$RESULT" 2>/dev/null
}

report_live_findings() {
  local drafts="$WORK_DIR/drafts.json" requests="$WORK_DIR/requests.jsonl" request
  [[ -n "${SECURITY_ADVISORY_TOKEN:-}" ]] || return 1
  advisory_api --paginate "repos/$GITHUB_REPOSITORY/security-advisories?state=draft&per_page=100" \
    >"$drafts" || return 1
  new_advisory_requests "$drafts" >"$requests" || return 1
  while IFS= read -r request; do
    advisory_api -X POST "repos/$GITHUB_REPOSITORY/security-advisories" --input - \
      <<<"$request" >/dev/null || return 1
  done <"$requests"
}

# --- public comment ---

# Prints the comment for the displayed result $1.
review_comment() {
  jq -r --arg marker "$COMMENT_MARKER" --arg result "$1" --arg sha "$HEAD_SHA" "$JQ_FUNCTIONS"'
    def finding_lines:
      "",
      "### \(.severity): \(.title | as_text)",
      "",
      "- **Location:** \(.file | as_text):\(.line)",
      "- **Weakness:** \(.cwe)",
      "- **Impact:** \(.impact | as_text)",
      "- **Fix:** \(.fix | as_text)";
    # The reason of the agent could hint at a live finding, so it is not published then.
    (live_findings | length > 0) as $alert
    | $marker,
      "## Security review",
      "",
      "**Result:** \($result)",
      "",
      (if $alert then "Security alert: details reported privately", "" else empty end),
      "**Reviewed commit:** \($sha)",
      "",
      "**Reason:** \(if $alert then "Not published because of the alert." else .reason | as_text end)",
      (new_findings[] | finding_lines)
  ' "$RESULT" 2>/dev/null
}

failure_comment() {
  cat <<COMMENT
$COMMENT_MARKER
## Security review

**Result:** Review failed

**Reviewed commit:** $HEAD_SHA

The security review could not be completed. This is no permission to merge.
COMMENT
}

# Prints the id of the comment that this script has posted before, if there is one.
find_own_comment() {
  local comments="$WORK_DIR/comments.json"
  gh api --paginate "repos/$GITHUB_REPOSITORY/issues/$PR_NUMBER/comments?per_page=100" \
    >"$comments" 2>/dev/null || return 1
  jq -rs --arg marker "$COMMENT_MARKER" '
    [.[][] | select(.user.login == "github-actions[bot]")
      | select(.body // "" | startswith($marker))][0].id // empty
  ' "$comments" 2>/dev/null
}

# Creates or updates the comment with the text from stdin.
publish_comment() {
  local request="$WORK_DIR/comment.json" id
  jq -Rs '{body: .}' >"$request"
  id="$(find_own_comment)" || return 1
  if [[ -n "$id" ]]; then
    gh api -X PATCH "repos/$GITHUB_REPOSITORY/issues/comments/$id" --input - \
      <"$request" >/dev/null 2>&1
  else
    gh api -X POST "repos/$GITHUB_REPOSITORY/issues/$PR_NUMBER/comments" --input - \
      <"$request" >/dev/null 2>&1
  fi
}

# --- outcome ---

fail() {
  echo "$1" >&2
  exit 1
}

# Replaces an older approval, then fails with the message $1.
fail_review() {
  failure_comment | publish_comment || fail "$1 The comment \"Review failed\" could not be posted."
  fail "$1"
}

main() {
  local result live_findings
  extract_result "${1:-}" || fail_review 'The security review returned no valid result.'
  live_findings="$(count_live_findings)" || fail_review 'The security review could not be read.'
  if ((live_findings > 0)); then
    report_live_findings ||
      fail_review 'The private report failed. Check SECURITY_ADVISORY_TOKEN and run the job again (ADR-0018).'
  fi
  result="$(displayed_result)"
  # GitHub rejects a comment that is too long; the short failure comment still fits.
  review_comment "$result" | publish_comment ||
    fail_review 'The comment of the security review could not be posted.'
  echo "Security review published: $result"
  [[ "$result" != "$FIX_BEFORE_MERGE" ]]
}

main "$@"
