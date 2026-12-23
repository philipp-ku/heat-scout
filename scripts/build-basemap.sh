#!/usr/bin/env bash
# Creates the tile file of the self-hosted base map (#76, ADR-0006), see docs/basemap.md.
#
# Usage: ./scripts/build-basemap.sh [YYYYMMDD]   (from any directory)
#   YYYYMMDD   date of the Protomaps build, see https://maps.protomaps.com/builds
# Requires Docker and Bash 4 or later. BASEMAP_OUTPUT overrides the path of the created file.
#
# Steps:
#   1. extracts an overview of the whole map area with low zoom levels
#   2. extracts both cities (basemap/region.geojson) with high zoom levels
#   3. merges both extracts and verifies the result
#   4. replaces the tile file and prints build, size and SHA-256
#
# Exit status: 0 on success, 1 if a step failed (an existing tile file stays untouched), 2 on wrong usage.
set -euo pipefail

readonly DEFAULT_BUILD=20261222
readonly BUILDS_URL='https://maps.protomaps.com/builds'
readonly IMAGE='protomaps/go-pmtiles:v1.31.2'

readonly OVERVIEW_BBOX='5.5,50.5,18.0,55.6'
readonly OVERVIEW_MAX_ZOOM=9
readonly CITIES_MIN_ZOOM=$((OVERVIEW_MAX_ZOOM + 1))
readonly CITIES_MAX_ZOOM=15

REPOSITORY="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
readonly REPOSITORY
readonly REGION_FILE="$REPOSITORY/basemap/region.geojson"
readonly OUTPUT="${BASEMAP_OUTPUT:-$REPOSITORY/frontend/public/basemap/tiles.pmtiles}"

work_dir=''

remove_work_dir() {
    if [[ -n "$work_dir" ]]; then
        rm -rf "$work_dir"
    fi
}

# The work directory is next to the output, so that the final move is atomic.
create_work_dir() {
    local output_dir
    output_dir="$(cd "$(dirname "$OUTPUT")" && pwd)"
    trap remove_work_dir EXIT
    work_dir="$(mktemp -d "$output_dir/.build-basemap.XXXXXX")"
    cp "$REGION_FILE" "$work_dir/region.geojson"
}

pmtiles() {
    docker run --rm --user "$(id -u):$(id -g)" \
        --mount "type=bind,source=$work_dir,target=/work" --workdir /work \
        "$IMAGE" "$@"
}

create_tiles() {
    local source="https://build.protomaps.com/$1.pmtiles"
    pmtiles extract "$source" overview.pmtiles \
        --bbox="$OVERVIEW_BBOX" --minzoom=0 --maxzoom="$OVERVIEW_MAX_ZOOM" &&
        pmtiles extract "$source" cities.pmtiles \
            --region=region.geojson --minzoom="$CITIES_MIN_ZOOM" --maxzoom="$CITIES_MAX_ZOOM" &&
        pmtiles merge overview.pmtiles cities.pmtiles tiles.pmtiles &&
        pmtiles verify tiles.pmtiles
}

sha256_of() {
    if command -v sha256sum >/dev/null; then
        sha256sum "$1"
    else
        shasum -a 256 "$1"
    fi | cut -d ' ' -f 1
}

print_result() {
    echo "Created $OUTPUT"
    echo "Build:   $1"
    echo "Size:    $(($(wc -c <"$OUTPUT"))) bytes"
    echo "SHA-256: $(sha256_of "$OUTPUT")"
}

main() {
    local build="${1-$DEFAULT_BUILD}"
    if (($# > 1)) || [[ ! "$build" =~ ^[0-9]{8}$ ]]; then
        echo "Usage: ./scripts/build-basemap.sh [YYYYMMDD]" >&2
        exit 2
    fi
    create_work_dir
    if ! create_tiles "$build"; then
        echo "build-basemap: creating the tiles from build $build failed." >&2
        echo "If this build is no longer offered, pass the date of a newer one from $BUILDS_URL" >&2
        exit 1
    fi
    mv -f "$work_dir/tiles.pmtiles" "$OUTPUT"
    print_result "$build"
}

main "$@"
