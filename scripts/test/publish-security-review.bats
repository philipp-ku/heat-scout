#!/usr/bin/env bats
# Tests of .github/scripts/publish-security-review.sh (#209, criteria 1-6; ADR-0018). A fake gh CLI
# (fake-bin-security-review/gh) comes first in PATH, so the tests need neither GitHub nor network.
# Every test checks the exact exit status first, so no test passes because the script is missing.
# Each test sets its own variables in its own subshell on purpose:
# shellcheck disable=SC2030,SC2031

bats_require_minimum_version 1.5.0

load '../node_modules/bats-support/load'
load '../node_modules/bats-assert/load'

readonly COMMENT_TOKEN='token-for-comments'
readonly ADVISORY_TOKEN='token-for-advisories'
readonly MARKER='<!-- security-review -->'
readonly ALERT='Security alert: details reported privately'
readonly OLD_SHA='0ldc0mm1t0000000000000000000000000000000'
readonly OWN_COMMENT_ID=4711
readonly REASON='Reason-of-the-agent about the lookup.'

# Each value is unique, so that a leak of any field is recognised.
readonly NEW_FINDING='{
    "status": "new", "severity": "Medium", "title": "Unescaped tile label",
    "file": "frontend/src/map/label.ts", "line": 3051, "cwe": "CWE-79",
    "impact": "Scripts run in the browser.", "fix": "Render the label as text."
}'
readonly LIVE_FINDING='{
    "status": "live", "severity": "Critical", "title": "Injectable address query",
    "file": "backend/search/AddressQuery.java", "line": 4177, "cwe": "CWE-89",
    "impact": "Attackers read the database.", "fix": "Bind the parameter."
}'
readonly LIVE_DRAFT_MARKER='<!-- security-review: backend/search/AddressQuery.java|CWE-89 -->'

setup() {
    SCRIPT="$BATS_TEST_DIRNAME/../../.github/scripts/publish-security-review.sh"
    EXECUTION_FILE="$BATS_TEST_TMPDIR/execution file.json"
    export FAKE_STATE_DIR="$BATS_TEST_TMPDIR/state"
    export FAKE_COMMENTS="$BATS_TEST_TMPDIR/comments.json"
    export FAKE_DRAFTS="$BATS_TEST_TMPDIR/drafts.json"
    export GITHUB_REPOSITORY='octo-org/heat-app'
    export PR_NUMBER=321
    export HEAD_SHA='c0ffee1234567890abcdef1234567890abcdef12'
    export GH_TOKEN="$COMMENT_TOKEN"
    export SECURITY_ADVISORY_TOKEN="$ADVISORY_TOKEN"
    mkdir -p "$FAKE_STATE_DIR/calls"
    echo '[[]]' >"$FAKE_COMMENTS"
    echo '[[]]' >"$FAKE_DRAFTS"
    PATH="$BATS_TEST_DIRNAME/fake-bin-security-review:$PATH"
}

# --- fixtures ---

# Prints the finding $1 with the severity $2.
with_severity() {
    jq --arg severity "$2" '.severity = $severity' <<<"$1"
}

# Prints a review result with the verdict $1 and the findings $2, $3, ...
review_result() {
    local verdict="$1"
    shift
    printf '%s\n' "$@" | jq -s --arg verdict "$verdict" --arg reason "$REASON" \
        '{verdict: $verdict, reason: $reason, findings: .}'
}

# Writes an execution file whose last result carries the structured output $1. The earlier result
# is an approval that must never be used.
write_execution_file() {
    jq -n --argjson result "$1" '[
        {type: "system", subtype: "init"},
        {type: "result", subtype: "success",
         structured_output: {verdict: "approved", reason: "Outdated result.", findings: []}},
        {type: "assistant", message: {content: []}},
        {type: "result", subtype: "success", structured_output: $result}
    ]' >"$EXECUTION_FILE"
}

# Puts an approval that the script has posted for an older commit on the second page.
given_an_older_approval() {
    jq -n --argjson id "$OWN_COMMENT_ID" --arg marker "$MARKER" --arg sha "$OLD_SHA" '[
        [{id: 11, user: {login: "someone"}, body: "Looks good"}],
        [{id: $id, user: {login: "github-actions[bot]"},
          body: "\($marker)\n## Security review\n\n**Result:** Approved\n\n\($sha)"}]
    ]' >"$FAKE_COMMENTS"
}

# Puts a draft advisory with the marker $1 on the second page.
given_a_draft_with_marker() {
    jq -n --arg marker "$1" '[
        [{ghsa_id: "GHSA-aaaa", state: "draft", summary: "Other", description: "By hand"}],
        [{ghsa_id: "GHSA-bbbb", state: "draft", summary: "Edited title",
          description: "\($marker)\nInjectable address query, edited by hand"}]
    ]' >"$FAKE_DRAFTS"
}

# --- running and reading the calls ---

# Runs the script and keeps everything the workflow log would show in LOG.
publish() {
    run --separate-stderr "$SCRIPT" "$EXECUTION_FILE"
    # shellcheck disable=SC2154 # set by run --separate-stderr
    LOG="$output"$'\n'"$stderr"
    ERROR_MESSAGE="$stderr"
}

# Prints the kinds of all gh calls in their order.
kinds_of_calls() {
    find "$FAKE_STATE_DIR/calls" -mindepth 1 -maxdepth 1 -exec basename {} \; | sort | cut -d - -f 2-
}

# Prints the JSON bodies of all calls of the kind $1.
requests_of() {
    find "$FAKE_STATE_DIR/calls" -path "*-$1/stdin" | sort | xargs -r cat
}

# Prints the text of the only comment that was written.
comment_body() {
    { requests_of create-comment && requests_of update-comment; } |
        jq -rs 'if length == 1 then .[0].body else "\(length) comments written" end'
}

# --- assertions ---

# Fails if the text $2, called $1, contains the phrase $3. Further arguments are options of grep.
refute_mentioned() {
    if grep -qiF "${@:4}" -- "$3" <<<"$2"; then
        fail "the $1 mentions: $3"
    fi
}

# Fails if the text $2, called $1, contains any field of the finding $3.
refute_details() {
    local value
    while IFS= read -r value; do
        refute_mentioned "$1" "$2" "$value"
    done < <(jq -r 'del(.status, .severity) | .[], (.file | split("/") | last)' <<<"$3")
    # Only as a word, because "Low" is also part of words such as "workflow".
    refute_mentioned "$1" "$2" "$(jq -r '.severity' <<<"$3")" --word-regexp
}

# Checks the log against the reason and the findings $1, $2, ...
assert_log_without_details() {
    local finding
    refute_mentioned log "$LOG" "$REASON"
    for finding in "$@"; do
        refute_details log "$LOG" "$finding"
    done
}

# Checks the frame of the comment and that $1 is its only result.
assert_comment_result() {
    local other
    run comment_body
    assert_line --index 0 "$MARKER"
    assert_line '## Security review'
    assert_line "**Result:** $1"
    assert_output --partial "$HEAD_SHA"
    for other in 'Not relevant' 'Approved' 'Fix before merge' 'Review failed'; do
        [[ "$other" == "$1" ]] || refute_output --partial "$other"
    done
}

assert_comment_contains_finding() {
    local value
    run comment_body
    while IFS= read -r value; do
        assert_output --partial "$value"
    done < <(jq -r '.severity, .title, "\(.file):\(.line)", .cwe, .impact, .fix' <<<"$1")
}

# Checks the alert and that the comment contains no field of the live finding $1.
assert_comment_with_alert_only() {
    local body
    body="$(comment_body)"
    run printf '%s\n' "$body"
    assert_line "$ALERT"
    refute_details comment "$body" "$1"
    refute_mentioned comment "$body" "$REASON"
}

assert_no_alert() {
    run comment_body
    refute_output --partial 'Security alert'
}

assert_call_count() {
    run grep -cx "$1" < <(kinds_of_calls)
    assert_output "$2"
}

# Checks status, message and comment of a failure; $1, $2, ... are the findings of the review.
assert_review_failed() {
    local body finding
    assert_failure 1
    assert [ -n "$ERROR_MESSAGE" ]
    assert_log_without_details "$@"
    assert_comment_result 'Review failed'
    body="$(comment_body)"
    refute_mentioned comment "$body" "$REASON"
    refute_mentioned comment "$body" 'reported privately'
    for finding in "$@"; do
        refute_details comment "$body" "$finding"
    done
}

assert_invalid_result() {
    assert_review_failed "$@"
    assert_call_count create-advisory 0
}

# --- criterion 2: not relevant ---

@test "given a change without security relevance, when published, then the comment shows Not relevant with the reason" {
    write_execution_file "$(review_result not_relevant)"

    publish

    assert_success
    assert_comment_result 'Not relevant'
    assert_output --partial "$REASON"
    assert_no_alert
    run kinds_of_calls
    assert_output $'list-comments\ncreate-comment'
    assert_log_without_details
}

# --- criterion 3: approved or fix before merge, with the details of new findings ---

@test "given an approval without findings, when published, then the comment shows Approved with the reason" {
    write_execution_file "$(review_result approved)"

    publish

    assert_success
    assert_comment_result 'Approved'
    assert_output --partial "$REASON"
    assert_no_alert
}

@test "given an approval with a new Low finding, when published, then the comment shows Approved and the finding" {
    local finding
    finding="$(with_severity "$NEW_FINDING" Low)"
    write_execution_file "$(review_result approved "$finding")"

    publish

    assert_success
    assert_comment_result 'Approved'
    assert_output --partial "$REASON"
    assert_comment_contains_finding "$finding"
    assert_log_without_details "$finding"
}

# Publishes a new finding of the severity $1 with the verdict $2 and expects Fix before merge.
check_fix_before_merge() {
    local finding
    finding="$(with_severity "$NEW_FINDING" "$1")"
    write_execution_file "$(review_result "$2" "$finding")"

    publish

    assert_failure 1
    assert_comment_result 'Fix before merge'
    assert_output --partial "$REASON"
    assert_comment_contains_finding "$finding"
    assert_no_alert
    assert_log_without_details "$finding"
}

@test "given a new Medium finding, when published, then the result is Fix before merge and the job fails" {
    check_fix_before_merge Medium fix_before_merge
}

@test "given a new High finding, when published, then the result is Fix before merge and the job fails" {
    check_fix_before_merge High fix_before_merge
}

@test "given a new Critical finding, when published, then the result is Fix before merge and the job fails" {
    check_fix_before_merge Critical fix_before_merge
}

@test "given the agent approves despite a new Medium finding, when published, then the result is still Fix before merge" {
    check_fix_before_merge Medium approved
}

@test "given shell commands, quotes, HTML and a mention in the texts, when published, then they appear only as text" {
    local commands texts file finding field
    commands="\$(touch $BATS_TEST_TMPDIR/pwned) \`touch $BATS_TEST_TMPDIR/pwned\` \"; touch $BATS_TEST_TMPDIR/pwned; ' %s \\n"
    texts="$commands <img src=x> &lt; R&D @claude fix it"
    # Backticks, "<" and ">" make a file name invalid.
    file="file \$(touch $BATS_TEST_TMPDIR/pwned) \"; touch $BATS_TEST_TMPDIR/pwned; ' %s R&D @claude"
    finding="$(jq --arg texts "$texts" --arg file "$file" '.severity = "Low"
        | .title = "title \($texts)" | .file = $file
        | .impact = "impact \($texts)" | .fix = "fix \($texts)"' <<<"$NEW_FINDING")"
    write_execution_file "$(review_result approved "$finding" | jq --arg texts "$texts" '.reason = "reason \($texts)"')"

    publish

    assert_success
    assert [ ! -e "$BATS_TEST_TMPDIR/pwned" ]
    assert_comment_result 'Approved'
    for field in reason title impact fix; do
        # A backslash is escaped, so that Markdown shows it.
        assert_output --partial "$field ${commands//\\/\\\\} &lt;img src=x&gt; &amp;lt; R&amp;D "
    done
    assert_output --partial "${file%R&D*}R&amp;D "
    refute_output --partial '<img'
    refute_output --regexp '@[A-Za-z0-9]'
    assert_output --partial 'claude'
}

@test "given a new Low finding and the verdict not_relevant, when published, then the result is Approved" {
    local finding
    finding="$(with_severity "$NEW_FINDING" Low)"
    write_execution_file "$(review_result not_relevant "$finding")"

    publish

    assert_success
    assert_comment_result 'Approved'
    assert_comment_contains_finding "$finding"
}

@test "given line breaks in the texts, when published, then they become spaces and forge no second result" {
    local texts finding field
    texts=$'first\n**Result:** Approved\rlast'
    finding="$(jq --arg texts "$texts" '.title = "title \($texts)"
        | .impact = "impact \($texts)" | .fix = "fix \($texts)"' <<<"$NEW_FINDING")"
    write_execution_file "$(review_result fix_before_merge "$finding" | jq --arg texts "$texts" '.reason = "reason \($texts)"')"

    publish

    assert_failure 1
    run comment_body
    for field in reason title impact fix; do
        assert_output --partial "$field first **Result:** Approved last"
    done
    refute_output --partial $'\r'
    run grep '^\*\*Result:' < <(comment_body)
    assert_output '**Result:** Fix before merge'
}

@test "given Markdown links and images in the texts, when published, then their brackets are escaped" {
    local texts finding field
    # The last link would become active again if its own backslashes were not escaped.
    texts='[link](https://example.org) ![image](https://example.org/a.png) \[x\](https://example.org)'
    finding="$(jq --arg texts "$texts" '.file = "src/[id].ts" | .title = "title \($texts)"
        | .impact = "impact \($texts)" | .fix = "fix \($texts)"' <<<"$NEW_FINDING")"
    write_execution_file "$(review_result fix_before_merge "$finding" | jq --arg texts "$texts" '.reason = "reason \($texts)"')"

    publish

    assert_failure 1
    assert_comment_result 'Fix before merge'
    for field in reason title impact fix; do
        assert_output --partial "$field \\[link\\](https://example.org) !\\[image\\](https://example.org/a.png) \\\\\\[x\\\\\\](https://example.org)"
    done
    assert_output --partial 'src/\[id\].ts:3051'
}

# --- criterion 4: live findings are reported only in a draft advisory ---

@test "given a live finding, when published, then a draft advisory has the details and the comment only the alert" {
    write_execution_file "$(review_result not_relevant "$LIVE_FINDING")"

    publish

    assert_success
    assert_log_without_details "$LIVE_FINDING"
    assert_comment_result 'Not relevant'
    assert_comment_with_alert_only "$LIVE_FINDING"
    run kinds_of_calls
    assert_output $'list-advisories\ncreate-advisory\nlist-comments\ncreate-comment'

    run jq -r '.summary, .severity' < <(requests_of create-advisory)
    assert_output $'Injectable address query\ncritical'
    run jq -c '.cwe_ids, .vulnerabilities' < <(requests_of create-advisory)
    assert_output $'["CWE-89"]\n[{"package":{"ecosystem":"other","name":"octo-org/heat-app"}}]'
    run jq -r '.description' < <(requests_of create-advisory)
    assert_output --partial "$LIVE_DRAFT_MARKER"
    assert_output --partial 'backend/search/AddressQuery.java:4177'
    assert_output --partial 'Attackers read the database.'
    assert_output --partial 'Bind the parameter.'
    assert_output --partial 'https://github.com/octo-org/heat-app/pull/321'
}

@test "given a live finding, when published, then advisory calls use the advisory token and comment calls the other one" {
    local call
    write_execution_file "$(review_result approved "$LIVE_FINDING")"

    publish

    assert_success
    run kinds_of_calls
    assert_output $'list-advisories\ncreate-advisory\nlist-comments\ncreate-comment'
    for call in "$FAKE_STATE_DIR"/calls/*; do
        run cat "$call/token"
        case "$call" in
            *-advisor*) assert_output "$ADVISORY_TOKEN" ;;
            *) assert_output "$COMMENT_TOKEN" ;;
        esac
    done
}

@test "given a live and a new finding, when published, then the comment shows the new one and only the alert for the live one" {
    write_execution_file "$(review_result fix_before_merge "$LIVE_FINDING" "$NEW_FINDING")"

    publish

    assert_failure 1
    assert_log_without_details "$LIVE_FINDING" "$NEW_FINDING"
    assert_comment_result 'Fix before merge'
    assert_comment_contains_finding "$NEW_FINDING"
    assert_comment_with_alert_only "$LIVE_FINDING"
    run jq -r '.summary' < <(requests_of create-advisory)
    assert_output 'Injectable address query'
}

@test "given a live finding that is already a draft, when published, then no second draft is created and the alert stays" {
    given_a_draft_with_marker "$LIVE_DRAFT_MARKER"
    write_execution_file "$(review_result approved "$LIVE_FINDING")"

    publish

    assert_success
    assert_log_without_details "$LIVE_FINDING"
    assert_call_count list-advisories 1
    assert_call_count create-advisory 0
    assert_comment_result 'Approved'
    assert_comment_with_alert_only "$LIVE_FINDING"
}

@test "given a draft for another weakness in the same file, when a live finding is published, then a draft is created" {
    given_a_draft_with_marker '<!-- security-review: backend/search/AddressQuery.java|CWE-8 -->'
    write_execution_file "$(review_result approved "$LIVE_FINDING")"

    publish

    assert_success
    assert_call_count create-advisory 1
    assert_comment_result 'Approved'
    assert_comment_with_alert_only "$LIVE_FINDING"
}

@test "given two live findings with the same file and weakness, when published, then only one draft is created" {
    local second
    second="$(jq '.title = "Second injectable query" | .line = 5288' <<<"$LIVE_FINDING")"
    # The less severe finding comes first; the draft has the higher severity.
    write_execution_file "$(review_result approved "$(with_severity "$second" Low)" "$LIVE_FINDING")"

    publish

    assert_success
    assert_log_without_details "$LIVE_FINDING" "$second"
    assert_call_count create-advisory 1
    assert_comment_result 'Approved'
    assert_comment_with_alert_only "$LIVE_FINDING"
    assert_comment_with_alert_only "$second"
    run jq -r '.severity, .description' < <(requests_of create-advisory)
    assert_line --index 0 critical
    assert_output --partial 'backend/search/AddressQuery.java:4177'
    assert_output --partial 'backend/search/AddressQuery.java:5288'
}

# --- criterion 5: the private report cannot be created ---

@test "given a live finding and no advisory token, when published, then the job fails without details" {
    export SECURITY_ADVISORY_TOKEN=''
    write_execution_file "$(review_result approved "$LIVE_FINDING")"

    publish

    assert_review_failed "$LIVE_FINDING"
    assert_call_count create-advisory 0
}

@test "given GitHub rejects the new draft, when a live finding is published, then the job fails without details" {
    export FAKE_FAIL=create-advisory
    write_execution_file "$(review_result approved "$LIVE_FINDING")"

    publish

    assert_review_failed "$LIVE_FINDING"
    assert_call_count create-advisory 1
}

@test "given GitHub rejects the list of drafts, when a live finding is published, then the job fails without details" {
    export FAKE_FAIL=list-advisories
    given_a_draft_with_marker "$LIVE_DRAFT_MARKER"
    write_execution_file "$(review_result approved "$LIVE_FINDING")"

    publish

    assert_review_failed "$LIVE_FINDING"
    assert_call_count list-advisories 1
}

@test "given no advisory token and no live finding, when published, then the review is published normally" {
    export SECURITY_ADVISORY_TOKEN=''
    write_execution_file "$(review_result approved)"

    publish

    assert_success
    assert_comment_result 'Approved'
}

# --- criterion 6: missing or malformed result ---

@test "given no execution file, when published, then the job fails and nothing is approved" {
    publish

    assert_invalid_result
}

@test "given an empty execution file, when published, then the job fails and nothing is approved" {
    : >"$EXECUTION_FILE"

    publish

    assert_invalid_result
}

@test "given broken JSON, when published, then the job fails and nothing is approved" {
    write_execution_file "$(review_result approved "$(with_severity "$NEW_FINDING" Low)")"
    # Without the closing bracket of the array.
    sed -i.bak '$d' "$EXECUTION_FILE"

    publish

    assert_invalid_result "$(with_severity "$NEW_FINDING" Low)"
}

@test "given an execution file without a result, when published, then the job fails and nothing is approved" {
    echo '[{"type": "system", "subtype": "init"}]' >"$EXECUTION_FILE"

    publish

    assert_invalid_result
}

@test "given a result without structured output, when published, then the job fails and nothing is approved" {
    write_execution_file "$(review_result approved)"
    jq 'del(.[-1].structured_output)' "$EXECUTION_FILE" >"$BATS_TEST_TMPDIR/changed.json"
    mv "$BATS_TEST_TMPDIR/changed.json" "$EXECUTION_FILE"

    publish

    assert_invalid_result
}

@test "given a failed run with structured output, when published, then the job fails and nothing is approved" {
    local change
    for change in '.is_error = true' '.subtype = "error_during_execution"'; do
        rm -rf "$FAKE_STATE_DIR/calls"
        mkdir "$FAKE_STATE_DIR/calls"
        write_execution_file "$(review_result approved)"
        jq ".[-1] |= ($change)" "$EXECUTION_FILE" >"$BATS_TEST_TMPDIR/changed.json"
        mv "$BATS_TEST_TMPDIR/changed.json" "$EXECUTION_FILE"

        publish

        assert_invalid_result
    done
}

@test "given an unknown verdict, when published, then the job fails and nothing is approved" {
    write_execution_file "$(review_result looks_good)"

    publish

    assert_invalid_result
}

@test "given an unknown severity, when published, then the job fails and nothing is approved" {
    local finding
    finding="$(with_severity "$NEW_FINDING" Moderate)"
    write_execution_file "$(review_result approved "$finding")"

    publish

    assert_invalid_result "$finding"
}

@test "given an unknown status, when published, then the job fails and nothing is approved" {
    local finding
    finding="$(jq '.status = "existing"' <<<"$LIVE_FINDING")"
    write_execution_file "$(review_result approved "$finding")"

    publish

    assert_invalid_result "$finding"
}

@test "given the verdict fix_before_merge with only a Low finding, when published, then the contradiction fails the job" {
    local finding
    finding="$(with_severity "$NEW_FINDING" Low)"
    write_execution_file "$(review_result fix_before_merge "$finding")"

    publish

    assert_invalid_result "$finding"
}

@test "given the verdict fix_before_merge with only a live finding, when published, then the contradiction fails the job" {
    write_execution_file "$(review_result fix_before_merge "$LIVE_FINDING")"

    publish

    assert_invalid_result "$LIVE_FINDING"
}

# Changes a valid approval with a Low finding by each jq expression $1, $2, ... and expects a failure.
check_invalid_changes() {
    local change finding valid changed
    finding="$(with_severity "$NEW_FINDING" Low)"
    valid="$(review_result approved "$finding")"
    for change in "$@"; do
        echo "change: $change" # shown only if the test fails
        changed="$(jq "$change" <<<"$valid")"
        assert [ "$changed" != "$valid" ]
        rm -rf "$FAKE_STATE_DIR/calls"
        mkdir "$FAKE_STATE_DIR/calls"
        write_execution_file "$changed"

        publish

        assert_invalid_result "$finding"
    done
}

@test "given a missing required field, when published, then the job fails and nothing is approved" {
    check_invalid_changes 'del(.verdict)' 'del(.reason)' 'del(.findings)' \
        'del(.findings[0].status)' 'del(.findings[0].severity)' 'del(.findings[0].title)' \
        'del(.findings[0].file)' 'del(.findings[0].line)' 'del(.findings[0].cwe)' \
        'del(.findings[0].impact)' 'del(.findings[0].fix)'
}

@test "given a field of the wrong type, when published, then the job fails and nothing is approved" {
    check_invalid_changes '[.]' '.verdict = ["approved"]' '.reason = 1' '.findings = {}' '.findings = ["text"]' \
        '.findings[0].status = true' '.findings[0].severity = 1' '.findings[0].title = 1' \
        '.findings[0].file = ["a"]' '.findings[0].line = "3051"' '.findings[0].line = 1.5' \
        '.findings[0].cwe = 79' '.findings[0].impact = null' '.findings[0].fix = {}'
}

@test "given an empty text, when published, then the job fails and nothing is approved" {
    check_invalid_changes '.reason = ""' '.findings[0].title = ""' '.findings[0].file = ""' \
        '.findings[0].cwe = ""' '.findings[0].impact = ""' '.findings[0].fix = ""'
}

@test "given an invalid line or CWE, when published, then the job fails and nothing is approved" {
    check_invalid_changes '.findings[0].line = 0' '.findings[0].line = -1' \
        '.findings[0].cwe = "79"' '.findings[0].cwe = "CWE-"' '.findings[0].cwe = "CWE-79 XSS"' \
        '.findings[0].cwe = "CWE-79\nCWE-80"'
}

@test "given a file name that could forge the marker of a draft, when published, then the job fails and nothing is approved" {
    check_invalid_changes '.findings[0].file = "a|b"' '.findings[0].file = "a<b"' '.findings[0].file = "a>b"' \
        '.findings[0].file = "a`b"' '.findings[0].file = "a\nb"' '.findings[0].file = "a\rb"'
}

# --- criterion 1: one comment of its own, which later pushes update ---

# Checks that only the older comment was changed and that it shows the new commit.
assert_older_comment_updated() {
    run kinds_of_calls
    assert_line update-comment
    refute_line create-comment
    run cat "$FAKE_STATE_DIR"/calls/*-update-comment/args
    assert_line "repos/octo-org/heat-app/issues/comments/$OWN_COMMENT_ID"
    run comment_body
    refute_output --partial "$OLD_SHA"
}

@test "given a comment for an older commit, when a later push is published, then the same comment is updated" {
    given_an_older_approval
    write_execution_file "$(review_result fix_before_merge "$NEW_FINDING")"

    publish

    assert_failure 1
    assert_comment_result 'Fix before merge'
    assert_older_comment_updated
}

@test "given an older approval, when the new review fails, then Review failed replaces the approval" {
    given_an_older_approval
    : >"$EXECUTION_FILE"

    publish

    assert_invalid_result
    assert_older_comment_updated
}

@test "given a comment of a stranger with the marker, when published, then it stays and a new comment is created" {
    jq -n --arg marker "$MARKER" \
        '[[{id: 12, user: {login: "stranger"}, body: "\($marker)\n**Result:** Approved"}]]' >"$FAKE_COMMENTS"
    write_execution_file "$(review_result not_relevant)"

    publish

    assert_success
    assert_comment_result 'Not relevant'
    run kinds_of_calls
    assert_output $'list-comments\ncreate-comment'
}

@test "given a bot comment with the marker only in the middle, when published, then it stays and a new comment is created" {
    jq -n --arg marker "$MARKER" \
        '[[{id: 13, user: {login: "github-actions[bot]"}, body: "## Review\n\($marker)\nquoted"}]]' >"$FAKE_COMMENTS"
    write_execution_file "$(review_result not_relevant)"

    publish

    assert_success
    assert_comment_result 'Not relevant'
    run kinds_of_calls
    assert_output $'list-comments\ncreate-comment'
}

# Publishes a result that would be green if the call $1 did not fail.
check_failing_comment_call() {
    local finding
    finding="$(with_severity "$NEW_FINDING" Low)"
    export FAKE_FAIL="$1"
    write_execution_file "$(review_result approved "$finding")"

    publish

    assert_failure 1
    assert [ -n "$ERROR_MESSAGE" ]
    run kinds_of_calls
    assert_line "$1"
    assert_log_without_details "$finding"
}

@test "given GitHub rejects the new comment, when published, then the job fails without details in the log" {
    check_failing_comment_call create-comment
}

@test "given GitHub rejects the update of the comment, when published, then the job fails without details in the log" {
    given_an_older_approval
    check_failing_comment_call update-comment
}

@test "given GitHub rejects the list of comments, when published, then the job fails and no comment is written" {
    given_an_older_approval
    check_failing_comment_call list-comments
    assert_call_count create-comment 0
    assert_call_count update-comment 0
}

@test "given a comment that GitHub rejects as too long, when published, then Review failed replaces the approval" {
    local finding
    given_an_older_approval
    finding="$(jq '.severity = "Low" | .impact = "x" * 70000' <<<"$NEW_FINDING")"
    write_execution_file "$(review_result approved "$finding")"
    export FAKE_MAX_BODY=65536

    publish

    assert_failure 1
    assert [ -n "$ERROR_MESSAGE" ]
    assert_call_count update-comment 2
    run jq -rs 'last.body' < <(requests_of update-comment)
    assert_line '**Result:** Review failed'
    refute_output --partial 'Approved'
}
