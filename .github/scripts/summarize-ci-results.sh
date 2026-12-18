#!/usr/bin/env bash
# Reads the results of the CI jobs that the Claude review needs as JSON
# (the `needs` context of ci.yml, passed as `toJSON(needs)`) from stdin and
# prints a Markdown table with one row per job. These results are final when
# the review starts, so no job can still be pending (issue #41, ADR-0009).
# Prints "all_green=true" as the first line if at least one job is listed and
# every job finished with success or skipped, otherwise "all_green=false".
set -euo pipefail

jq -r '
  to_entries
  | sort_by(.key)
  | (map(.value.result == "success" or .value.result == "skipped")
     | length > 0 and all) as $green
  | "all_green=\($green)",
    "| Job | Result |",
    "| --- | --- |",
    (.[] | "| \(.key) | \(.value.result) |")
'
