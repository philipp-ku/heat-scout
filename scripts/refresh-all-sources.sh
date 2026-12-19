#!/usr/bin/env bash
# Refreshes the data of all import sources with one command (#60, US-106).
#
# Usage: ./scripts/refresh-all-sources.sh   (from any directory; it works in the repository root)
# Requires Bash 4 or later (macOS ships Bash 3.2; install a newer one, e.g. with Homebrew).
#
# Steps:
#   1. builds the api and import images once, so the API migrates the current schema and the parallel
#      runs do not build the import image concurrently
#   2. starts db and api and waits until they are healthy (the API owns the schema)
#   3. asks the import application for its sources (--list-sources); an error or an empty list aborts
#   4. runs one import per source in parallel; every output line carries the prefix "[<source>] "
#   5. prints the exit status per source
#
# Exit status: 0 if every source succeeded, 1 if at least one source failed, another non-zero status if a
# step before the imports failed. INT and TERM stop the running imports; the script then exits with 130
# (INT) or 143 (TERM).
set -euo pipefail

readonly IMPORT_RUN=(docker compose --profile import run --rm --no-deps import)

declare -A pids=()

cd "$(dirname "${BASH_SOURCE[0]}")/.."

prepare_stack() {
    docker compose --profile import build api import
    docker compose up -d --wait db api
}

list_sources() {
    local output
    output="$("${IMPORT_RUN[@]}" --list-sources)" || return
    if [[ -z "${output//[[:space:]]/}" ]]; then
        echo "refresh-all-sources: the import application reported no source" >&2
        return 1
    fi
    printf '%s\n' "$output"
}

prefix_lines() {
    local line
    while IFS= read -r line; do
        printf '[%s] %s\n' "$1" "$line"
    done
}

run_import() {
    local source="$1"
    "${IMPORT_RUN[@]}" "--source=$source" 2>&1 | prefix_lines "$source"
}

stop_imports() {
    local exit_status="$1" pid
    for pid in "${pids[@]}"; do
        pkill -TERM -P "$pid" 2>/dev/null || true
        kill -TERM "$pid" 2>/dev/null || true
    done
    wait || true
    echo "refresh-all-sources: interrupted, stopped the running imports" >&2
    exit "$exit_status"
}

start_imports() {
    local source
    for source in "$@"; do
        run_import "$source" &
        pids[$source]=$!
    done
}

wait_and_summarize() {
    local failed=0 source status
    for source in "$@"; do
        status=0
        wait "${pids[$source]}" || status=$?
        if ((status == 0)); then
            echo "$source: OK (0)"
        else
            echo "$source: FAILED ($status)"
            failed=1
        fi
    done
    return "$failed"
}

main() {
    prepare_stack
    local sources_output
    sources_output="$(list_sources)"
    local sources
    mapfile -t sources <<<"$sources_output"
    trap 'stop_imports 130' INT
    trap 'stop_imports 143' TERM
    start_imports "${sources[@]}"
    wait_and_summarize "${sources[@]}"
}

main "$@"
