#!/usr/bin/env bats
# Tests of scripts/create-hamburg-snapshot.sh (#93, criteria 1 and 2; #159, criterion 10; #192, criterion 7). A fake curl
# (fake-bin-snapshot/curl) comes first in PATH and answers with the small responses in
# fixtures-snapshot, so the tests need neither network nor Docker.
# Each test sets its own FAKE_* variables in its own subshell on purpose:
# shellcheck disable=SC2030,SC2031

bats_require_minimum_version 1.5.0

load '../node_modules/bats-support/load'
load '../node_modules/bats-assert/load'

readonly TARGET_SCENARIO_URL='https://geodienste.hamburg.de/wfs_zielszenario_kwp?SERVICE=WFS&VERSION=2.0.0&REQUEST=GetFeature&TYPENAMES=de.hh.up%3Azielszenario'
readonly ADDRESSES_URL='https://geodienste.hamburg.de/HH_WFS_DOG?SERVICE=WFS&VERSION=2.0.0&REQUEST=GetFeature&TYPENAMES=dog%3AHauskoordinaten&PROPERTYNAME=iso19112%3Aposition%2Cdog%3Ahausschluessel%2Cdog%3Astrassenname%2Cdog%3Ahausnummer%2Cdog%3Ahausnummernzusatz%2Cdog%3Apostleitzahl%2Cdog%3Aortsteilname%2Cdog%3Aregierungsbezirk'
readonly BOROUGHS_URL='https://geodienste.hamburg.de/HH_WFS_DOG?SERVICE=WFS&VERSION=2.0.0&REQUEST=GetFeature&TYPENAMES=dog%3ARegierungsbezirke&PROPERTYNAME=iso19112%3AgeographicIdentifier%2Cdog%3Aregierungsbezirk'
readonly SOLAR_URL='https://geodienste.hamburg.de/wfs_solarpotenzialanalyse?SERVICE=WFS&VERSION=2.0.0&REQUEST=GetFeature&TYPENAMES=de.hh.up%3Agebaeude&PROPERTYNAME=de.hh.up%3Abuildingid%2Cde.hh.up%3Aeignung%2Cde.hh.up%3Apower%2Cde.hh.up%3Apvarea%2Cde.hh.up%3Acalcurl_pv%2Cde.hh.up%3Ageom'
readonly ROOF_SIDES_URL='https://geodienste.hamburg.de/wfs_solarpotenzialanalyse?SERVICE=WFS&VERSION=2.0.0&REQUEST=GetFeature&TYPENAMES=de.hh.up%3Adachseiten&PROPERTYNAME=de.hh.up%3Abuildingid%2Cde.hh.up%3Aeignung%2Cde.hh.up%3Apower%2Cde.hh.up%3Aaspect%2Cde.hh.up%3Aslope%2Cde.hh.up%3Aaufstd%2Cde.hh.up%3Aertkwp_k%2Cde.hh.up%3Aertkwp_ka'

readonly RESPONSES=(
    zielszenario.hits zielszenario.features
    hauskoordinaten.hits hauskoordinaten.features
    regierungsbezirke.hits regierungsbezirke.features
    gebaeude.hits gebaeude.features
    dachseiten.hits dachseiten.features
)

setup() {
    REPOSITORY="$BATS_TEST_DIRNAME/../.."
    SCRIPT="$REPOSITORY/scripts/create-hamburg-snapshot.sh"
    # The space shows that paths are quoted.
    PARENT="$BATS_TEST_TMPDIR/my snapshots"
    TARGET="$PARENT/2026-12-23"
    export FAKE_STATE_DIR="$BATS_TEST_TMPDIR/state"
    export FAKE_RESPONSES_DIR="$BATS_TEST_TMPDIR/responses"
    export TMPDIR="$BATS_TEST_TMPDIR/tmp"
    mkdir -p "$PARENT" "$FAKE_STATE_DIR" "$TMPDIR"
    cp -R "$BATS_TEST_DIRNAME/fixtures-snapshot" "$FAKE_RESPONSES_DIR"
    : >"$FAKE_STATE_DIR/requests"
    PATH="$BATS_TEST_DIRNAME/fake-bin-snapshot:$PATH"
}

# Applies the sed expression $2 to the response $1.
change_response() {
    local file="$FAKE_RESPONSES_DIR/$1.xml"
    sed "$2" "$file" >"$BATS_TEST_TMPDIR/changed.xml"
    ! cmp -s "$file" "$BATS_TEST_TMPDIR/changed.xml" || fail "the expression $2 does not change $1"
    mv "$BATS_TEST_TMPDIR/changed.xml" "$file"
}

# Replaces the response $1 with an exception report, which the service sends with status 200.
replace_with_exception_report() {
    cat >"$FAKE_RESPONSES_DIR/$1.xml" <<'XML'
<?xml version='1.0' encoding='UTF-8'?>
<ows:ExceptionReport xmlns:ows="http://www.opengis.net/ows/1.1" version="2.0.0">
  <ows:Exception exceptionCode="NoApplicableCode">
    <ows:ExceptionText>The service is not available.</ows:ExceptionText>
  </ows:Exception>
</ows:ExceptionReport>
XML
}

# Prints the attribution text that docs/data-sources.md requires for the source $1.
documented_attribution_of() {
    sed -n "/^## $1:/,/^## /s/^| Attribution text | \*\*Required:\*\* \"\([^\"]*\)\".*/\1/p" \
        "$REPOSITORY/docs/data-sources.md"
}

# Runs the JavaScript $1 with the parsed manifest as "manifest" and the target directory as "target".
query_manifest() {
    node -e "
        const fs = require('node:fs')
        const target = process.argv[1]
        const manifest = JSON.parse(fs.readFileSync(target + '/manifest.json', 'utf8'))
        $1
    " "$TARGET"
}

assert_no_request() {
    run cat "$FAKE_STATE_DIR/requests"
    assert_output ''
}

assert_no_temporary_files() {
    run ls -A "$TMPDIR"
    assert_output ''
}

assert_nothing_left_behind() {
    run ls -A "$PARENT"
    assert_output ''
    assert_no_temporary_files
}

# Asserts that the script exits 1 with every pattern in "$@" in the message on stderr and leaves
# no files behind.
assert_failed_snapshot() {
    local pattern
    run --separate-stderr "$SCRIPT" "$TARGET"

    assert_failure 1
    for pattern in "$@"; do
        # shellcheck disable=SC2154 # set by run --separate-stderr
        assert_regex "$stderr" "$pattern"
    done
    assert_nothing_left_behind
}

# --- criterion 1: the responses are stored as files, requested exactly like the import does ---

@test "given all downloads succeed, when the snapshot is created, then it holds the ten unchanged responses and the manifest" {
    run "$SCRIPT" "$TARGET"

    assert_success
    run ls -A "$TARGET"
    assert_output "$(printf '%s\n' manifest.json "${RESPONSES[@]/%/.xml.gz}" | LC_ALL=C sort)"
    local response
    for response in "${RESPONSES[@]}"; do
        gunzip -c "$TARGET/$response.xml.gz" >"$BATS_TEST_TMPDIR/stored.xml"
        run cmp "$BATS_TEST_TMPDIR/stored.xml" "$FAKE_RESPONSES_DIR/$response.xml"
        assert_success
    done
}

@test "given all downloads succeed, when the snapshot is created, then stdout names the target and the feature count per layer" {
    run --separate-stderr "$SCRIPT" "$TARGET"

    assert_success
    assert_output --partial "$TARGET"
    assert_line --regexp 'zielszenario.*[^0-9]3([^0-9]|$)'
    assert_line --regexp '[Hh]auskoordinaten.*[^0-9]12([^0-9]|$)'
    assert_line --regexp '[Rr]egierungsbezirke.*[^0-9]2([^0-9]|$)'
    assert_line --regexp 'gebaeude.*[^0-9]4([^0-9]|$)'
    assert_line --regexp 'dachseiten.*[^0-9]3([^0-9]|$)'
}

@test "given all downloads succeed, when the snapshot is created, then it sends ten requests and the hits of a layer come before its features" {
    run "$SCRIPT" "$TARGET"

    assert_success
    run sort "$FAKE_STATE_DIR/requests"
    assert_output "$(printf '%s\n' \
        "$TARGET_SCENARIO_URL&RESULTTYPE=hits" "$TARGET_SCENARIO_URL" \
        "$ADDRESSES_URL&RESULTTYPE=hits" "$ADDRESSES_URL" \
        "$BOROUGHS_URL&RESULTTYPE=hits" "$BOROUGHS_URL" \
        "$SOLAR_URL&RESULTTYPE=hits" "$SOLAR_URL" \
        "$ROOF_SIDES_URL&RESULTTYPE=hits" "$ROOF_SIDES_URL" | sort)"
    local url
    for url in "$TARGET_SCENARIO_URL" "$ADDRESSES_URL" "$BOROUGHS_URL" "$SOLAR_URL" "$ROOF_SIDES_URL"; do
        run grep -F -- "$url" "$FAKE_STATE_DIR/requests"
        assert_output "$url&RESULTTYPE=hits"$'\n'"$url"
    done
}

@test "given a slow service, when the snapshot is created, then each request has the time limit of the import" {
    run "$SCRIPT" "$TARGET"

    assert_success
    run sort "$FAKE_STATE_DIR/max-times"
    assert_output "$(printf '%s\n' \
        'dachseiten.features 1200' 'dachseiten.hits 1200' \
        'gebaeude.features 1200' 'gebaeude.hits 1200' \
        'hauskoordinaten.features 1200' 'hauskoordinaten.hits 1200' \
        'regierungsbezirke.features 1200' 'regierungsbezirke.hits 1200' \
        'zielszenario.features 300' 'zielszenario.hits 300')"
}

@test "given the layers, properties and addresses in the backend, when the snapshot is created, then it requests exactly these" {
    run "$SCRIPT" "$TARGET"

    assert_success
    # Prints the requests of the Hamburg imports in the snapshot from the Java constants and application.yml.
    # shellcheck disable=SC2016 # JavaScript template strings
    run node -e '
        const read = (file) => require("node:fs").readFileSync(process.argv[1] + "/backend/" + file, "utf8")
        const java = (name) => read("adapters/src/main/java/de/myheatplan/adapters/importing/hamburg/" + name + ".java")
        const constant = (source, name) => source.match(new RegExp(` ${name} = "([^"]*)";`))[1]
        const propertyNames = (source) =>
          source.match(/ PROPERTY_NAMES = List\.of\(([^;]*)\);/)[1].split(",").map((term) =>
            term.split("+").map((part) => part.trim()).map((part) =>
              part.startsWith("\"") ? part.slice(1, -1)
                : part === "GEOMETRY.getLocalPart()" ? source.match(/ GEOMETRY = new QName\("[^"]*", "([^"]*)"\)/)[1]
                : constant(source, part)).join(""))
        const baseUrl = (source) =>
          read("app-import/src/main/resources/application.yml")
            .match(new RegExp(`^    ${source}:\\n      wfs:\\n(?: +#.*\\n)* +base-url: (\\S+)$`, "m"))[1]
        const requests = (source, layer, properties) => {
          const features = `${baseUrl(source)}?SERVICE=WFS&VERSION=2.0.0&REQUEST=GetFeature`
            + `&TYPENAMES=${encodeURIComponent(layer)}`
            + (properties.length ? `&PROPERTYNAME=${encodeURIComponent(properties.join(","))}` : "")
          return [`${features}&RESULTTYPE=hits`, features]
        }
        const [client, addresses, boroughs, solar, roofSides] =
          ["HamburgWfsClient", "HamburgAddressSource", "HamburgBoroughNames", "HamburgSolarPotentialSource",
            "HamburgRoofSides"].map(java)
        console.log([
          ...requests("hamburg", constant(client, "TARGET_SCENARIO_TYPE_NAME"), []),
          ...requests("hamburg-addresses", constant(addresses, "TYPE_NAME"), propertyNames(addresses)),
          ...requests("hamburg-addresses", constant(boroughs, "TYPE_NAME"), propertyNames(boroughs)),
          ...requests("hamburg-solar-potential", constant(solar, "TYPE_NAME"), propertyNames(solar)),
          ...requests("hamburg-solar-potential", constant(roofSides, "TYPE_NAME"), propertyNames(roofSides)),
        ].join("\n"))
    ' "$REPOSITORY"
    assert_success
    assert_equal "$(sort "$FAKE_STATE_DIR/requests")" "$(sort <<<"$output")"
}

@test "given a relative target, when the snapshot is created, then it is written relative to the current directory" {
    cd "$PARENT"

    run "$SCRIPT" relative

    assert_success
    assert [ -s "$PARENT/relative/manifest.json" ]
}

@test "given a successful run, when it ends, then the work directory was next to the target and is gone" {
    run "$SCRIPT" "$TARGET"

    assert_success
    run sort -u "$FAKE_STATE_DIR/work-dirs"
    assert_output --regexp "^$(cd "$PARENT" && pwd -P)/\.create-hamburg-snapshot\.[A-Za-z0-9]{6}(/[^/]+)?\$"
    run ls -A "$PARENT"
    assert_output '2026-12-23'
    assert_no_temporary_files
}

# --- criterion 1: incomplete or inconsistent downloads fail with the layer in the message ---

@test "given an HTTP error, when the snapshot is created, then it exits 1, names the layer and leaves nothing behind" {
    FAKE_HTTP_ERROR=zielszenario.hits assert_failed_snapshot 'de\.hh\.up:zielszenario'
    FAKE_HTTP_ERROR=hauskoordinaten.features assert_failed_snapshot 'dog:Hauskoordinaten'
    FAKE_HTTP_ERROR=regierungsbezirke.features assert_failed_snapshot 'dog:Regierungsbezirke'
    FAKE_HTTP_ERROR=gebaeude.features assert_failed_snapshot 'de\.hh\.up:gebaeude'
    FAKE_HTTP_ERROR=dachseiten.hits assert_failed_snapshot 'de\.hh\.up:dachseiten'
}

@test "given an aborted connection, when the snapshot is created, then it exits 1, names the layer and leaves nothing behind" {
    FAKE_ABORT=zielszenario.features assert_failed_snapshot 'de\.hh\.up:zielszenario'
    FAKE_ABORT=hauskoordinaten.hits assert_failed_snapshot 'dog:Hauskoordinaten'
    FAKE_ABORT=gebaeude.features assert_failed_snapshot 'de\.hh\.up:gebaeude'
    FAKE_ABORT=dachseiten.features assert_failed_snapshot 'de\.hh\.up:dachseiten'
}

@test "given an exception report with status 200 instead of the hits, when the snapshot is created, then it exits 1 and names the layer" {
    replace_with_exception_report regierungsbezirke.hits

    assert_failed_snapshot 'dog:Regierungsbezirke'
}

@test "given an exception report with status 200 instead of the features, when the snapshot is created, then it exits 1 and names the layer" {
    replace_with_exception_report hauskoordinaten.features

    assert_failed_snapshot 'dog:Hauskoordinaten'
}

@test "given features without the closing root element, when the snapshot is created, then it exits 1 and names the layer" {
    # All 12 members are there, so only the missing end shows that the response is incomplete.
    change_response hauskoordinaten.features 's|</wfs:FeatureCollection>||'

    assert_failed_snapshot 'dog:Hauskoordinaten'
}

@test "given fewer features than announced, when the snapshot is created, then it exits 1 and names the layer and both numbers" {
    # The 12 members are on one line, so counting lines instead of elements would give 1.
    change_response hauskoordinaten.hits 's/numberMatched="12"/numberMatched="13"/'

    assert_failed_snapshot 'dog:Hauskoordinaten' '(^|[^0-9])12([^0-9]|$)' '(^|[^0-9])13([^0-9]|$)'
}

@test "given fewer buildings than announced, when the snapshot is created, then it exits 1 and names the solar layer and both numbers" {
    change_response gebaeude.hits 's/numberMatched="4"/numberMatched="5"/'

    assert_failed_snapshot 'de\.hh\.up:gebaeude' '(^|[^0-9])4([^0-9]|$)' '(^|[^0-9])5([^0-9]|$)'
}

@test "given fewer roof sides than announced, when the snapshot is created, then it exits 1 and names their layer and both numbers" {
    change_response dachseiten.hits 's/numberMatched="3"/numberMatched="4"/'

    assert_failed_snapshot 'de\.hh\.up:dachseiten' '(^|[^0-9])3([^0-9]|$)' '(^|[^0-9])4([^0-9]|$)'
}

@test "given more features than announced, when the snapshot is created, then it exits 1 and names the layer and both numbers" {
    change_response zielszenario.hits 's/numberMatched="3"/numberMatched="1"/'

    assert_failed_snapshot 'de\.hh\.up:zielszenario' '(^|[^0-9])3([^0-9]|$)' '(^|[^0-9])1([^0-9]|$)'
}

@test "given features without any member, when the snapshot is created, then it exits 1 and names the layer and both numbers" {
    change_response regierungsbezirke.features '/<wfs:member>/,/<\/wfs:member>/d'

    assert_failed_snapshot 'dog:Regierungsbezirke' '(^|[^0-9])0([^0-9]|$)' '(^|[^0-9])2([^0-9]|$)'
}

@test "given an empty layer, when the snapshot is created, then it exits 1 and names the layer" {
    change_response regierungsbezirke.hits 's/numberMatched="2"/numberMatched="0"/'
    change_response regierungsbezirke.features '/<wfs:member>/,/<\/wfs:member>/d'

    assert_failed_snapshot 'dog:Regierungsbezirke has no features'
}

@test "given hits whose number is unknown, when the snapshot is created, then it exits 1 and names the layer" {
    change_response regierungsbezirke.hits 's/numberMatched="2"/numberMatched="unknown"/'

    assert_failed_snapshot 'dog:Regierungsbezirke'
}

@test "given hits without the attribute numberMatched, when the snapshot is created, then it exits 1 and names the layer" {
    change_response zielszenario.hits 's/ numberMatched="3"//'

    assert_failed_snapshot 'de\.hh\.up:zielszenario'
}

# Sends the signal $1 to the script and its children, as the terminal does, during a download.
assert_interrupted_run_leaves_nothing_behind() {
    export FAKE_HANG=hauskoordinaten.features
    local pid status=0 deadline=$((SECONDS + 10))
    set -m # own process group, and SIGINT is not ignored
    "$SCRIPT" "$TARGET" >"$BATS_TEST_TMPDIR/output" 2>&1 3>&- &
    pid=$!
    set +m
    until [[ -e "$FAKE_STATE_DIR/hanging" ]]; do
        kill -0 "$pid" 2>/dev/null || fail "the script ended early: $(cat "$BATS_TEST_TMPDIR/output")"
        ((SECONDS < deadline)) || fail 'the download did not start within 10 seconds'
        sleep 0.1
    done

    kill -s "$1" -- "-$pid"
    wait "$pid" || status=$?

    assert_not_equal "$status" 0
    assert_nothing_left_behind
}

@test "given a running download, when the script is interrupted with Ctrl-C, then it fails and leaves nothing behind" {
    assert_interrupted_run_leaves_nothing_behind INT
}

@test "given a running download, when the script is terminated, then it fails and leaves nothing behind" {
    assert_interrupted_run_leaves_nothing_behind TERM
}

# --- criterion 2: the manifest describes the snapshot ---

@test "given a snapshot, when its manifest is read, then it has the download time in UTC" {
    local before after
    before="$(date -u +%Y-%m-%dT%H:%M:%SZ)"

    run "$SCRIPT" "$TARGET"

    assert_success
    after="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
    run query_manifest 'console.log(manifest.downloadedAt)'
    assert_success
    assert_output --regexp '^[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}Z$'
    # This format sorts by time.
    assert [ ! "$output" \< "$before" ]
    assert [ ! "$output" \> "$after" ]
}

@test "given a snapshot, when its manifest is read, then all three sources have their license and the attribution from docs/data-sources.md" {
    local target_scenario addresses solar
    target_scenario="$(documented_attribution_of DS-HH-04)"
    addresses="$(documented_attribution_of DS-HH-05)"
    solar="$(documented_attribution_of DS-HH-06)"
    assert [ -n "$target_scenario" ]
    assert [ -n "$addresses" ]
    assert [ -n "$solar" ]

    run "$SCRIPT" "$TARGET"

    assert_success
    run query_manifest '
        for (const { id, license, attribution } of manifest.sources) {
          console.log([id, license.id, license.url, attribution].join("|"))
        }'
    assert_success
    assert_output "DS-HH-04|dl-de/by-2-0|https://www.govdata.de/dl-de/by-2-0|$target_scenario
DS-HH-05|dl-de/by-2-0|https://www.govdata.de/dl-de/by-2-0|$addresses
DS-HH-06|dl-de/by-2-0|https://www.govdata.de/dl-de/by-2-0|$solar"
}

@test "given a snapshot, when its manifest is read, then every file has its source, request URL and feature count" {
    run "$SCRIPT" "$TARGET"

    assert_success
    run query_manifest '
        for (const { id, files } of manifest.sources) {
          for (const { name, featureCount, url } of files) {
            console.log(JSON.stringify([id, name, featureCount, url]))
          }
        }'
    assert_success
    assert_equal "$(sort <<<"$output")" "$(sort <<JSON
["DS-HH-04","zielszenario.hits.xml.gz",3,"$TARGET_SCENARIO_URL&RESULTTYPE=hits"]
["DS-HH-04","zielszenario.features.xml.gz",3,"$TARGET_SCENARIO_URL"]
["DS-HH-05","hauskoordinaten.hits.xml.gz",12,"$ADDRESSES_URL&RESULTTYPE=hits"]
["DS-HH-05","hauskoordinaten.features.xml.gz",12,"$ADDRESSES_URL"]
["DS-HH-05","regierungsbezirke.hits.xml.gz",2,"$BOROUGHS_URL&RESULTTYPE=hits"]
["DS-HH-05","regierungsbezirke.features.xml.gz",2,"$BOROUGHS_URL"]
["DS-HH-06","gebaeude.hits.xml.gz",4,"$SOLAR_URL&RESULTTYPE=hits"]
["DS-HH-06","gebaeude.features.xml.gz",4,"$SOLAR_URL"]
["DS-HH-06","dachseiten.hits.xml.gz",3,"$ROOF_SIDES_URL&RESULTTYPE=hits"]
["DS-HH-06","dachseiten.features.xml.gz",3,"$ROOF_SIDES_URL"]
JSON
)"
}

@test "given a snapshot, when its manifest is read, then size and SHA-256 match the stored files" {
    run "$SCRIPT" "$TARGET"

    assert_success
    run query_manifest '
        const files = manifest.sources.flatMap((source) => source.files)
        const sha256 = (content) => require("node:crypto").createHash("sha256").update(content).digest("hex")
        for (const { name, size, sha256: checksum } of files) {
          const content = fs.readFileSync(target + "/" + name)
          console.log(name, size === content.length, checksum === sha256(content))
        }'
    assert_success
    assert_equal "$(sort <<<"$output")" "$(printf '%s.xml.gz true true\n' "${RESPONSES[@]}" | sort)"
}

# --- an existing target is never overwritten ---

assert_target_refused() {
    run --separate-stderr "$SCRIPT" "$TARGET"

    assert_failure 1
    assert_regex "$stderr" '2026-12-23'
    assert_no_request
    run ls -A "$PARENT"
    assert_output '2026-12-23'
}

@test "given an existing target directory, when the snapshot is created, then it exits 1 without a request and keeps the directory" {
    mkdir "$TARGET"
    echo 'old snapshot' >"$TARGET/manifest.json"

    assert_target_refused

    run cat "$TARGET/manifest.json"
    assert_output 'old snapshot'
    run ls -A "$TARGET"
    assert_output 'manifest.json'
}

@test "given an existing file as the target, when the snapshot is created, then it exits 1 without a request and keeps the file" {
    echo 'a file' >"$TARGET"

    assert_target_refused

    run cat "$TARGET"
    assert_output 'a file'
}

@test "given a broken symbolic link as the target, when the snapshot is created, then it exits 1 without a request and keeps the link" {
    ln -s missing "$TARGET"

    assert_target_refused

    run readlink "$TARGET"
    assert_output 'missing'
}

@test "given a target in a missing directory, when the snapshot is created, then it exits 1 without a request and creates nothing" {
    run --separate-stderr "$SCRIPT" "$PARENT/missing/2026-12-23"

    assert_failure 1
    assert_regex "$stderr" 'missing'
    assert_no_request
    assert_nothing_left_behind
}

# --- usage errors ---

assert_usage_error() {
    run --separate-stderr "$SCRIPT" "$@"

    assert_failure 2
    assert_output ''
    assert_regex "$stderr" '[Uu]sage: .*create-hamburg-snapshot\.sh'
    assert_no_request
}

@test "given no or an empty argument, when the script runs, then it prints the usage and exits 2" {
    assert_usage_error
    assert_usage_error ''
}

@test "given two arguments, when the script runs, then it prints the usage and exits 2" {
    assert_usage_error "$TARGET" "$PARENT/other"
    assert_nothing_left_behind
}
