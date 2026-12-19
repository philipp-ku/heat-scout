#!/usr/bin/env bats
# Tests of scripts/refresh-all-sources.sh (#60, US-106 criteria 1-3). A fake docker CLI
# (fake-bin/docker) comes first in PATH, so the tests need neither Docker nor network.
# Each test sets its own FAKE_* variables in its own subshell on purpose:
# shellcheck disable=SC2030,SC2031

load '../node_modules/bats-support/load'
load '../node_modules/bats-assert/load'

readonly IMPORT_RUN='compose --profile import run --rm --no-deps import'

setup() {
    SCRIPT="$BATS_TEST_DIRNAME/../refresh-all-sources.sh"
    export FAKE_DOCKER_LOG="$BATS_TEST_TMPDIR/docker-calls.log"
    export FAKE_STATE_DIR="$BATS_TEST_TMPDIR/state"
    mkdir -p "$FAKE_STATE_DIR"
    : >"$FAKE_DOCKER_LOG"
    PATH="$BATS_TEST_DIRNAME/fake-bin:$PATH"
}

# Prints the source names of all import runs the script started, one per line, sorted.
started_sources() {
    grep -F -- "$IMPORT_RUN --source=" "$FAKE_DOCKER_LOG" | sed "s/^.*--source=//" | sort || true
}

assert_no_import_started() {
    run started_sources
    assert_output ''
}

# Waits up to 10 seconds until the fake docker has written the marker $1.
wait_for_marker() {
    local deadline=$((SECONDS + 10))
    until [[ -e "$FAKE_STATE_DIR/$1" ]]; do
        ((SECONDS < deadline)) || fail "marker $1 not written within 10 seconds"
        sleep 0.1
    done
}

assert_docker_called() {
    run grep -Fx -- "$1" "$FAKE_DOCKER_LOG"
    assert_success
}

# --- criterion 1: one run per source in parallel, exit status per source ---

@test "given both sources succeed, when the refresh runs, then it exits 0 and the summary lists both with status 0" {
    run "$SCRIPT"

    assert_success
    assert_line 'berlin: OK (0)'
    assert_line 'hamburg: OK (0)'
    run started_sources
    assert_output $'berlin\nhamburg'
}

@test "given each run waits until the other has started, when the refresh runs, then both succeed because they run in parallel" {
    export FAKE_BARRIER=1

    run "$SCRIPT"

    assert_success
    assert_line 'berlin: OK (0)'
    assert_line 'hamburg: OK (0)'
    refute_output --partial 'barrier timeout'
}

# --- criterion 2: a failing source does not stop the others, the script fails ---

@test "given berlin exits 1, when the refresh runs, then hamburg still runs to the end and the script exits 1 naming both" {
    export FAKE_EXIT_berlin=1
    export FAKE_DELAY_hamburg=1

    run "$SCRIPT"

    assert_failure 1
    assert_line 'berlin: FAILED (1)'
    assert_line 'hamburg: OK (0)'
    assert [ -e "$FAKE_STATE_DIR/finished-hamburg" ]
}

@test "given hamburg exits 2, when the refresh runs, then the script exits 1" {
    export FAKE_EXIT_hamburg=2

    run "$SCRIPT"

    assert_failure 1
    assert_line 'berlin: OK (0)'
    assert_line 'hamburg: FAILED (2)'
}

# --- the source list comes from the import application ---

@test "given --list-sources reports three sources, when the refresh runs, then exactly these three are started" {
    export FAKE_SOURCES='berlin bremen hamburg'

    run "$SCRIPT"

    assert_success
    assert_line 'berlin: OK (0)'
    assert_line 'bremen: OK (0)'
    assert_line 'hamburg: OK (0)'
    run started_sources
    assert_output $'berlin\nbremen\nhamburg'
}

@test "given --list-sources fails, when the refresh runs, then no import starts and the exit status is non-zero" {
    export FAKE_LIST_EXIT=1

    run "$SCRIPT"

    assert_failure
    assert_docker_called "$IMPORT_RUN --list-sources"
    assert_no_import_started
}

@test "given --list-sources reports no source, when the refresh runs, then no import starts and the exit status is non-zero" {
    export FAKE_SOURCES=''

    run "$SCRIPT"

    assert_failure
    assert_docker_called "$IMPORT_RUN --list-sources"
    assert_no_import_started
}

# --- preparation steps: a failing build or stack start aborts before any import ---

@test "given the build of the api and import images fails, when the refresh runs, then no import starts and the exit status is non-zero" {
    export FAKE_BUILD_EXIT=1

    run "$SCRIPT"

    assert_failure
    assert_docker_called 'compose --profile import build api import'
    assert_no_import_started
}

@test "given starting db and api fails, when the refresh runs, then no import starts and the exit status is non-zero" {
    export FAKE_UP_EXIT=1

    run "$SCRIPT"

    assert_failure
    assert_docker_called 'compose up -d --wait db api'
    assert_no_import_started
}

# --- output of the runs ---

@test "given runs that print several lines, when the refresh runs, then every output line of a run carries its source prefix" {
    export FAKE_OUTPUT_berlin=$'berlin line one\nberlin line two'
    export FAKE_STDERR_berlin='berlin error line'
    export FAKE_OUTPUT_hamburg='hamburg line one'

    run "$SCRIPT"

    assert_success
    assert_line '[berlin] berlin line one'
    assert_line '[berlin] berlin line two'
    assert_line '[berlin] berlin error line'
    assert_line '[hamburg] hamburg line one'
    refute_line 'berlin line one'
    refute_line 'berlin line two'
    refute_line 'berlin error line'
    refute_line 'hamburg line one'
}

# --- interruption: INT and TERM stop the running imports ---

@test "given two long-running imports, when the refresh receives TERM, then it stops both runs and exits 143" {
    export FAKE_DELAY_berlin=30
    export FAKE_DELAY_hamburg=30
    "$SCRIPT" >"$BATS_TEST_TMPDIR/output.log" 2>&1 3>&- &
    local script_pid=$!
    wait_for_marker started-berlin
    wait_for_marker started-hamburg

    kill -TERM "$script_pid"
    local status=0
    wait "$script_pid" || status=$?

    assert_equal "$status" 143
    run cat "$BATS_TEST_TMPDIR/output.log"
    assert_output --partial 'interrupted, stopped the running imports'
    assert [ ! -e "$FAKE_STATE_DIR/finished-berlin" ]
    assert [ ! -e "$FAKE_STATE_DIR/finished-hamburg" ]
    run pgrep -f "$BATS_TEST_DIRNAME/fake-bin/docker"
    assert_failure
}
