#!/usr/bin/env bash
# Stores the responses of the Hamburg WFS that the Hamburg imports of the supply areas, the
# addresses and the solar potential with its roof sides request as a snapshot (#93, #159, #192), see
# docs/hamburg-snapshot.md.
#
# Usage: ./scripts/create-hamburg-snapshot.sh <directory>   (from any directory)
#   <directory>   the snapshot directory to create; it must not exist, its parent directory must
# Requires access to geodienste.hamburg.de, curl, gzip and Bash 4 or later (macOS ships Bash 3.2).
#
# Steps:
#   1. downloads the feature count (hits) and all features of each layer
#   2. checks that every layer is complete and compresses the responses
#   3. writes manifest.json with the origin, license, counts and checksums of the files
#   4. moves the finished snapshot to <directory> and prints the feature count per layer
#
# Exit status: 0 on success, 1 if a step failed (no snapshot is created), 2 on wrong usage.
set -euo pipefail

# The responses are handled as bytes; tr of macOS rejects some of them in a UTF-8 locale.
export LC_ALL=C

# The requests must equal those of HamburgWfsClient, HamburgAddressSource, HamburgBoroughNames,
# HamburgSolarPotentialSource and HamburgRoofSides in the backend, and
# scripts/hamburg-snapshot/nginx.conf must know them.
readonly WFS_HOST='https://geodienste.hamburg.de'
readonly LAYERS=(zielszenario hauskoordinaten regierungsbezirke gebaeude dachseiten)

# Bash 3.2 has no associative arrays.
if ((BASH_VERSINFO[0] < 4)); then
    echo 'create-hamburg-snapshot: Bash 4 or later is required' >&2
    exit 1
fi
declare -rA BASE_URLS=(
    [zielszenario]="$WFS_HOST/wfs_zielszenario_kwp"
    [hauskoordinaten]="$WFS_HOST/HH_WFS_DOG"
    [regierungsbezirke]="$WFS_HOST/HH_WFS_DOG"
    [gebaeude]="$WFS_HOST/wfs_solarpotenzialanalyse"
    [dachseiten]="$WFS_HOST/wfs_solarpotenzialanalyse"
)
declare -rA TYPE_NAMES=(
    [zielszenario]='de.hh.up:zielszenario'
    [hauskoordinaten]='dog:Hauskoordinaten'
    [regierungsbezirke]='dog:Regierungsbezirke'
    [gebaeude]='de.hh.up:gebaeude'
    [dachseiten]='de.hh.up:dachseiten'
)
declare -rA PROPERTY_NAMES=(
    [zielszenario]=''
    [hauskoordinaten]='iso19112:position,dog:hausschluessel,dog:strassenname,dog:hausnummer,dog:hausnummernzusatz,dog:postleitzahl,dog:ortsteilname,dog:regierungsbezirk'
    [regierungsbezirke]='iso19112:geographicIdentifier,dog:regierungsbezirk'
    [gebaeude]='de.hh.up:buildingid,de.hh.up:eignung,de.hh.up:power,de.hh.up:pvarea,de.hh.up:calcurl_pv,de.hh.up:geom'
    [dachseiten]='de.hh.up:buildingid,de.hh.up:eignung,de.hh.up:power,de.hh.up:aspect,de.hh.up:slope,de.hh.up:aufstd,de.hh.up:ertkwp_k,de.hh.up:ertkwp_ka'
)
# Longest duration of one request in seconds, like the timeouts of the imports.
declare -rA MAX_SECONDS=(
    [zielszenario]=300
    [hauskoordinaten]=1200
    [regierungsbezirke]=1200
    [gebaeude]=1200
    [dachseiten]=1200
)

# License and attribution texts as documented in docs/data-sources.md.
readonly LICENSE_ID='dl-de/by-2-0'
readonly LICENSE_URL='https://www.govdata.de/dl-de/by-2-0'
readonly TARGET_SCENARIO_ATTRIBUTION='Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft'
readonly ADDRESSES_ATTRIBUTION='Freie und Hansestadt Hamburg, Landesbetrieb Geoinformation und Vermessung'
readonly SOLAR_POTENTIAL_ATTRIBUTION='Freie und Hansestadt Hamburg, Landesbetrieb Geoinformation und Vermessung (LGV)'

declare -A feature_counts=()
work_dir=''

fail() {
    echo "create-hamburg-snapshot: $1" >&2
    exit 1
}

remove_work_dir() {
    if [[ -n "$work_dir" ]]; then
        rm -rf "$work_dir"
    fi
}

require_free_target() {
    if [[ -e "$1" || -L "$1" ]]; then
        fail "$1 already exists; pass a new directory"
    fi
}

# The work directory is next to the target, so that the final move is atomic.
create_work_dir() {
    trap remove_work_dir EXIT
    work_dir="$(mktemp -d "$1/.create-hamburg-snapshot.XXXXXX")"
}

percent_encode() {
    local value="${1//:/%3A}"
    printf '%s' "${value//,/%2C}"
}

# Prints the request URL of the response $2 (hits or features) of the layer $1.
request_url() {
    local layer="$1" url
    url="${BASE_URLS[$layer]}?SERVICE=WFS&VERSION=2.0.0&REQUEST=GetFeature"
    url+="&TYPENAMES=$(percent_encode "${TYPE_NAMES[$layer]}")"
    if [[ -n "${PROPERTY_NAMES[$layer]}" ]]; then
        url+="&PROPERTYNAME=$(percent_encode "${PROPERTY_NAMES[$layer]}")"
    fi
    if [[ "$2" == hits ]]; then
        url+='&RESULTTYPE=hits'
    fi
    printf '%s' "$url"
}

# Prints the start tag of the root element of the file $1 if it is a wfs:FeatureCollection.
feature_collection_tag() {
    local pattern='^(<\?xml[^>]*>)?[[:space:]]*(<wfs:FeatureCollection[[:space:]][^>]*>)'
    if [[ "$(head -c 65536 "$1")" =~ $pattern ]]; then
        printf '%s' "${BASH_REMATCH[2]}"
    fi
}

# Downloads the response $2 (hits or features) of the layer $1 to the work directory.
download() {
    local layer="$1" kind="$2" type_name="${TYPE_NAMES[$1]}" file="$work_dir/$1.$2.xml"
    curl --fail --silent --show-error --compressed \
        --connect-timeout 30 --max-time "${MAX_SECONDS[$layer]}" \
        --output "$file" "$(request_url "$layer" "$kind")" ||
        fail "downloading the $kind of $type_name failed"
    if [[ -z "$(feature_collection_tag "$file")" ]]; then
        fail "the $kind response of $type_name is no wfs:FeatureCollection"
    fi
}

# Prints the number of features that the hits response of the layer $1 announces.
announced_count() {
    local pattern='[[:space:]]numberMatched="([0-9]{1,18})"'
    [[ "$(feature_collection_tag "$work_dir/$1.hits.xml")" =~ $pattern ]] ||
        fail "the hits response of ${TYPE_NAMES[$1]} has no number of features"
    printf '%s' "$((10#${BASH_REMATCH[1]}))"
}

# Prints the number of wfs:member elements in the file $1. The response may be one line of several
# hundred MB, so it is split at every tag instead of being read as a whole.
count_members() {
    tr '>' '\n' <"$1" | awk '/<wfs:member$/ { count++ } END { print count + 0 }'
}

require_complete_features() {
    local type_name="${TYPE_NAMES[$1]}" announced="$2" file="$work_dir/$1.features.xml" count
    local pattern='</wfs:FeatureCollection>[[:space:]]*$'
    [[ "$(tail -c 1024 "$file")" =~ $pattern ]] ||
        fail "the features response of $type_name is incomplete: its end is missing"
    count="$(count_members "$file")"
    if ((count != announced)); then
        fail "$type_name has $count features, but the hits response announces $announced"
    fi
    if ((count == 0)); then
        fail "$type_name has no features"
    fi
}

snapshot_layer() {
    local layer="$1" count
    echo "Downloading ${TYPE_NAMES[$layer]}"
    download "$layer" hits
    count="$(announced_count "$layer")"
    download "$layer" features
    require_complete_features "$layer" "$count"
    gzip "$work_dir/$layer.hits.xml" "$work_dir/$layer.features.xml"
    feature_counts[$layer]="$count"
}

sha256_of() {
    if command -v sha256sum >/dev/null; then
        sha256sum "$1"
    else
        shasum -a 256 "$1"
    fi | cut -d ' ' -f 1
}

# Prints the manifest entry of the response $2 (hits or features) of the layer $1.
print_file_entry() {
    local name="$1.$2.xml.gz" url size checksum
    url="$(request_url "$1" "$2")"
    size="$(($(wc -c <"$work_dir/$name")))"
    checksum="$(sha256_of "$work_dir/$name")"
    printf '        {"name": "%s", "url": "%s", "featureCount": %s, "size": %s, "sha256": "%s"}' \
        "$name" "$url" "${feature_counts[$1]}" "$size" "$checksum"
}

# Prints the manifest entry of the source $1 with the attribution text $2 and the layers in the
# remaining arguments.
print_source_entry() {
    local id="$1" attribution="$2" separator='' layer kind
    shift 2
    printf '    {\n      "id": "%s",\n' "$id"
    printf '      "license": {"id": "%s", "url": "%s"},\n' "$LICENSE_ID" "$LICENSE_URL"
    printf '      "attribution": "%s",\n      "files": [\n' "$attribution"
    for layer in "$@"; do
        for kind in hits features; do
            printf '%s' "$separator"
            print_file_entry "$layer" "$kind"
            separator=$',\n'
        done
    done
    printf '\n      ]\n    }'
}

print_manifest() {
    printf '{\n  "downloadedAt": "%s",\n  "sources": [\n' "$1"
    print_source_entry DS-HH-04 "$TARGET_SCENARIO_ATTRIBUTION" zielszenario
    printf ',\n'
    print_source_entry DS-HH-05 "$ADDRESSES_ATTRIBUTION" hauskoordinaten regierungsbezirke
    printf ',\n'
    print_source_entry DS-HH-06 "$SOLAR_POTENTIAL_ATTRIBUTION" gebaeude dachseiten
    printf '\n  ]\n}\n'
}

# Makes the snapshot readable for the nginx process of the replay, which runs as another user.
make_readable() {
    chmod 755 "$work_dir"
    chmod 644 "$work_dir"/*
}

print_result() {
    local layer
    echo "Created $1"
    for layer in "${LAYERS[@]}"; do
        echo "${TYPE_NAMES[$layer]}: ${feature_counts[$layer]} features"
    done
}

main() {
    if (($# != 1)) || [[ -z "$1" ]]; then
        echo "Usage: ./scripts/create-hamburg-snapshot.sh <directory>" >&2
        exit 2
    fi
    local parent target downloaded_at layer
    parent="$(dirname -- "$1")"
    target="$parent/$(basename -- "$1")"
    require_free_target "$target"
    [[ -d "$parent" ]] || fail "the directory $parent does not exist"
    create_work_dir "$parent"
    downloaded_at="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
    for layer in "${LAYERS[@]}"; do
        snapshot_layer "$layer"
    done
    print_manifest "$downloaded_at" >"$work_dir/manifest.json"
    make_readable
    # The download takes minutes, and mv would move the snapshot into a directory created meanwhile.
    require_free_target "$target"
    mv "$work_dir" "$target"
    print_result "$target"
}

main "$@"
