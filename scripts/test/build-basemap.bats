#!/usr/bin/env bats
# Tests of scripts/build-basemap.sh (#76, criterion 1). A fake docker CLI
# (fake-bin-basemap/docker) comes first in PATH, so the tests need neither Docker nor network.
# Each test sets its own FAKE_* variables in its own subshell on purpose:
# shellcheck disable=SC2030,SC2031

bats_require_minimum_version 1.5.0

load '../node_modules/bats-support/load'
load '../node_modules/bats-assert/load'

readonly PINNED_BUILD=20261222

setup() {
    REPOSITORY="$BATS_TEST_DIRNAME/../.."
    SCRIPT="$REPOSITORY/scripts/build-basemap.sh"
    export FAKE_STATE_DIR="$BATS_TEST_TMPDIR/state"
    export TMPDIR="$BATS_TEST_TMPDIR/tmp"
    export BASEMAP_OUTPUT="$BATS_TEST_TMPDIR/output/tiles.pmtiles"
    mkdir -p "$FAKE_STATE_DIR" "$TMPDIR" "$BATS_TEST_TMPDIR/output"
    : >"$FAKE_STATE_DIR/calls"
    PATH="$BATS_TEST_DIRNAME/fake-bin-basemap:$PATH"
}

# Prints the logged docker calls of the go-pmtiles command $1.
calls_of() {
    grep "^$1 " "$FAKE_STATE_DIR/calls" || true
}

sha256_of() {
    if command -v sha256sum >/dev/null; then
        sha256sum "$1"
    else
        shasum -a 256 "$1"
    fi | cut -d ' ' -f 1
}

assert_no_docker_call() {
    run cat "$FAKE_STATE_DIR/calls"
    assert_output ''
}

assert_work_files_removed() {
    local directory
    assert [ -s "$FAKE_STATE_DIR/work-dirs" ]
    while read -r directory; do
        assert [ ! -e "$directory" ]
    done <"$FAKE_STATE_DIR/work-dirs"
    run ls -A "$TMPDIR"
    assert_output ''
}

assert_only_the_tile_file_in_the_output_directory() {
    run ls -A "$(dirname "$BASEMAP_OUTPUT")"
    assert_output 'tiles.pmtiles'
}

# --- the production step is repeatable: pinned build, areas and zoom levels ---

@test "given no argument, when the build runs, then it extracts overview and cities from the pinned build, merges and verifies" {
    run "$SCRIPT"

    assert_success
    run cut -d ' ' -f 1 "$FAKE_STATE_DIR/calls"
    assert_output $'extract\nextract\nmerge\nverify'
    run calls_of extract
    assert_line --regexp "source=https://build\.protomaps\.com/$PINNED_BUILD\.pmtiles bbox=5\.5,50\.5,18(\.0)?,55\.6 minzoom=0? maxzoom=9 region=\$"
    assert_line --regexp "source=https://build\.protomaps\.com/$PINNED_BUILD\.pmtiles bbox= minzoom=10 maxzoom=15 region=yes\$"
}

@test "given the cities extract, when the build runs, then its region is one rectangle around Berlin and one around Hamburg" {
    run "$SCRIPT"

    assert_success
    # Prints west, south, east and north of every polygon in the GeoJSON file.
    run node -e '
        const polygonsOf = (json) =>
          json.features?.flatMap(polygonsOf) ??
          (json.geometry ? polygonsOf(json.geometry) : json.type === "Polygon" ? [json.coordinates] : json.coordinates)
        const region = JSON.parse(require("node:fs").readFileSync(process.argv[1], "utf8"))
        const boxes = polygonsOf(region).map(([ring]) => {
          const [xs, ys] = [ring.map(([x]) => x), ring.map(([, y]) => y)]
          return [Math.min(...xs), Math.min(...ys), Math.max(...xs), Math.max(...ys)].join(" ")
        })
        console.log(boxes.sort().join("\n"))
    ' "$FAKE_STATE_DIR/region.geojson"
    assert_output $'13 52.3 13.85 52.72\n9.65 53.35 10.4 53.8'
}

@test "given the current user, when the build runs, then every container runs as this user and is removed" {
    run "$SCRIPT"

    assert_success
    run grep -vc " user=$(id -u):$(id -g) rm=yes" "$FAKE_STATE_DIR/calls"
    assert_output '0'
    assert [ -s "$FAKE_STATE_DIR/calls" ]
}

@test "given a build date, when the build runs, then both extracts use this build instead of the pinned one" {
    run "$SCRIPT" 20270115

    assert_success
    assert_output --partial '20270115'
    refute_output --partial "$PINNED_BUILD"
    run grep -c 'source=https://build.protomaps.com/20270115.pmtiles ' "$FAKE_STATE_DIR/calls"
    assert_output '2'
}

# --- the result: moved only on success, with measured size and checksum ---

@test "given an existing tile file, when the build succeeds, then it is replaced and no work files stay behind" {
    echo 'old tiles' >"$BASEMAP_OUTPUT"

    run "$SCRIPT"

    assert_success
    run wc -c <"$BASEMAP_OUTPUT"
    assert_output --regexp '^ *1234567$'
    assert_only_the_tile_file_in_the_output_directory
    assert_work_files_removed
}

@test "given a successful build, when it ends, then it prints the build, the size in bytes and the SHA-256 of the file" {
    run "$SCRIPT"

    assert_success
    assert_output --partial "$PINNED_BUILD"
    assert_output --partial '1234567'
    assert_output --partial "$(sha256_of "$BASEMAP_OUTPUT")"
}

@test "given no output override, when the build runs, then the file is written to frontend/public/basemap" {
    # A copy of the repository layout, so that a real tile file of the developer stays untouched.
    local copy="$BATS_TEST_TMPDIR/repository"
    mkdir -p "$copy/scripts" "$copy/frontend/public/basemap"
    cp "$SCRIPT" "$copy/scripts/"
    cp -R "$REPOSITORY/basemap" "$copy/"
    unset BASEMAP_OUTPUT

    run "$copy/scripts/build-basemap.sh"

    assert_success
    assert [ -s "$copy/frontend/public/basemap/tiles.pmtiles" ]
}

# --- failures: the existing file stays, status 1, hint to a newer build ---

assert_failed_build_keeps_the_old_file() {
    export FAKE_FAIL="$1"
    echo 'old tiles' >"$BASEMAP_OUTPUT"

    run "$SCRIPT"

    assert_failure 1
    assert_output --partial "$PINNED_BUILD"
    assert_output --partial 'newer'
    assert_output --partial 'https://maps.protomaps.com/builds'
    run cat "$BASEMAP_OUTPUT"
    assert_output 'old tiles'
    assert_only_the_tile_file_in_the_output_directory
    assert_work_files_removed
}

@test "given the overview extract fails, when the build runs, then it exits 1, names the build and keeps the old file" {
    assert_failed_build_keeps_the_old_file overview
}

@test "given the cities extract fails, when the build runs, then it exits 1, names the build and keeps the old file" {
    assert_failed_build_keeps_the_old_file cities
}

@test "given the merge fails, when the build runs, then it exits 1, names the build and keeps the old file" {
    assert_failed_build_keeps_the_old_file merge
}

@test "given the merged file is invalid, when the build runs, then it exits 1, names the build and keeps the old file" {
    assert_failed_build_keeps_the_old_file verify
}

@test "given no tile file yet, when the build fails, then none is created" {
    export FAKE_FAIL=cities

    run "$SCRIPT"

    assert_failure 1
    assert [ ! -e "$BASEMAP_OUTPUT" ]
}

# --- usage errors ---

assert_usage_error() {
    run --separate-stderr "$SCRIPT" "$@"

    assert_failure 2
    assert_output ''
    # shellcheck disable=SC2154 # set by run --separate-stderr
    assert_regex "$stderr" '[Uu]sage: .*build-basemap\.sh'
    assert_no_docker_call
}

@test "given an argument that is not a date of 8 digits, when the build runs, then it prints the usage and exits 2" {
    assert_usage_error 2026-12-22
    assert_usage_error 2026122
    assert_usage_error 202612222
    assert_usage_error latest
    assert_usage_error ''
}

@test "given two arguments, when the build runs, then it prints the usage and exits 2" {
    assert_usage_error 20261222 20261223
}
