#!/usr/bin/env bash
# Reads the check runs of a commit as JSON (GitHub API
# "commits/{sha}/check-runs") from stdin and prints a Markdown table of all
# check runs except the Claude review itself, which is still running while
# it reads this (issue #36, ADR-0009).
# Prints "all_green=true" as the first line if at least one check run is
# listed and every listed check run has completed with success, skipped or
# neutral, otherwise "all_green=false".
set -euo pipefail

readonly own_check_prefix="Claude Review"

jq -r --arg own "$own_check_prefix" '
  [.check_runs[] | select(.name | startswith($own) | not)]
  | sort_by(.name)
  | (map(.status == "completed"
         and (.conclusion == "success"
              or .conclusion == "skipped"
              or .conclusion == "neutral"))
     | length > 0 and all) as $green
  | "all_green=\($green)",
    "| Check | Status | Conclusion |",
    "| --- | --- | --- |",
    (.[] | "| \(.name) | \(.status) | \(.conclusion // "-") |")
'
