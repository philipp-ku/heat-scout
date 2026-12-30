#!/usr/bin/env bats
# Tests of the replay of a Hamburg snapshot (#93, criteria 3 and 4; #159, criterion 10; #192, criterion 7): scripts/hamburg-snapshot/nginx.conf
# in a real nginx container and the Compose override scripts/hamburg-snapshot/compose.yml.
# Needs Docker, but no access to Hamburg: scripts/create-hamburg-snapshot.sh creates the replayed
# snapshot with the fake curl from the small responses in fixtures-snapshot.

bats_require_minimum_version 1.5.0

load '../node_modules/bats-support/load'
load '../node_modules/bats-assert/load'

readonly TARGET_SCENARIO='/wfs_zielszenario_kwp?SERVICE=WFS&VERSION=2.0.0&REQUEST=GetFeature&TYPENAMES=de.hh.up%3Azielszenario'
readonly ADDRESSES='/HH_WFS_DOG?SERVICE=WFS&VERSION=2.0.0&REQUEST=GetFeature&TYPENAMES=dog%3AHauskoordinaten&PROPERTYNAME=iso19112%3Aposition%2Cdog%3Ahausschluessel%2Cdog%3Astrassenname%2Cdog%3Ahausnummer%2Cdog%3Ahausnummernzusatz%2Cdog%3Apostleitzahl%2Cdog%3Aortsteilname%2Cdog%3Aregierungsbezirk'
readonly BOROUGHS='/HH_WFS_DOG?SERVICE=WFS&VERSION=2.0.0&REQUEST=GetFeature&TYPENAMES=dog%3ARegierungsbezirke&PROPERTYNAME=iso19112%3AgeographicIdentifier%2Cdog%3Aregierungsbezirk'
readonly SOLAR='/wfs_solarpotenzialanalyse?SERVICE=WFS&VERSION=2.0.0&REQUEST=GetFeature&TYPENAMES=de.hh.up%3Agebaeude&PROPERTYNAME=de.hh.up%3Abuildingid%2Cde.hh.up%3Aeignung%2Cde.hh.up%3Apower%2Cde.hh.up%3Apvarea%2Cde.hh.up%3Acalcurl_pv%2Cde.hh.up%3Ageom'
readonly ROOF_SIDES='/wfs_solarpotenzialanalyse?SERVICE=WFS&VERSION=2.0.0&REQUEST=GetFeature&TYPENAMES=de.hh.up%3Adachseiten&PROPERTYNAME=de.hh.up%3Abuildingid%2Cde.hh.up%3Aeignung%2Cde.hh.up%3Apower%2Cde.hh.up%3Aaspect%2Cde.hh.up%3Aslope%2Cde.hh.up%3Aaufstd%2Cde.hh.up%3Aertkwp_k%2Cde.hh.up%3Aertkwp_ka'

set_paths() {
    REPOSITORY="$(cd "$BATS_TEST_DIRNAME/../.." && pwd)"
    FIXTURES="$BATS_TEST_DIRNAME/fixtures-snapshot"
    SNAPSHOT="$BATS_FILE_TMPDIR/snapshot"
}

# Runs docker compose in the repository root without the settings of the developer.
compose() {
    (cd "$REPOSITORY" && docker compose --env-file /dev/null "$@")
}

# Prints the merged configuration with the override as JSON.
override_config() {
    HAMBURG_SNAPSHOT_DIR="$SNAPSHOT" compose -f docker-compose.yml \
        -f scripts/hamburg-snapshot/compose.yml --profile import config --format json
}

# Prints the result of the JavaScript expression $1 on the merged configuration "config".
query_override() {
    local json
    json="$(override_config)" || return
    node -e "
        const config = JSON.parse(require('node:fs').readFileSync(0, 'utf8'))
        const value = $1
        console.log(typeof value === 'string' ? value : JSON.stringify(value))
    " <<<"$json"
}

create_snapshot() {
    mkdir "$BATS_FILE_TMPDIR/state" &&
        PATH="$BATS_TEST_DIRNAME/fake-bin-snapshot:$PATH" FAKE_RESPONSES_DIR="$FIXTURES" \
            FAKE_STATE_DIR="$BATS_FILE_TMPDIR/state" \
            "$REPOSITORY/scripts/create-hamburg-snapshot.sh" "$SNAPSHOT"
}

# Waits up to 10 seconds until nginx answers at $1 with any status.
wait_until_answering() {
    local deadline=$((SECONDS + 10))
    until curl --noproxy '*' --silent --output /dev/null "$1"; do
        if ((SECONDS >= deadline)); then
            echo "nginx does not answer at $1"
            docker logs "$(cat "$BATS_FILE_TMPDIR/container")"
            return 1
        fi
        sleep 0.1
    done
}

start_replay() {
    local image address
    [[ -f "$REPOSITORY/scripts/hamburg-snapshot/nginx.conf" ]] ||
        { echo 'scripts/hamburg-snapshot/nginx.conf is missing' && return 1; }
    create_snapshot &&
        image="$(query_override 'config.services["hamburg-snapshot"].image')" &&
        docker run --detach --publish 127.0.0.1::80 \
            --mount "type=bind,source=$REPOSITORY/scripts/hamburg-snapshot/nginx.conf,target=/etc/nginx/conf.d/default.conf,readonly" \
            --mount "type=bind,source=$SNAPSHOT,target=/snapshot,readonly" \
            "$image" >"$BATS_FILE_TMPDIR/container" &&
        address="$(docker port "$(cat "$BATS_FILE_TMPDIR/container")" 80/tcp)" &&
        wait_until_answering "http://$address/" &&
        echo "http://$address" >"$BATS_FILE_TMPDIR/replay-url"
}

# A failed start is reported by the tests that need the replay, so that the Compose tests still run.
setup_file() {
    set_paths
    start_replay >"$BATS_FILE_TMPDIR/start.log" 2>&1 || true
}

teardown_file() {
    if [[ -s "$BATS_FILE_TMPDIR/container" ]]; then
        docker rm --force --volumes "$(cat "$BATS_FILE_TMPDIR/container")" >/dev/null
    fi
}

setup() {
    set_paths
}

require_replay() {
    [[ -s "$BATS_FILE_TMPDIR/replay-url" ]] ||
        fail "the replay did not start: $(cat "$BATS_FILE_TMPDIR/start.log")"
    REPLAY_URL="$(cat "$BATS_FILE_TMPDIR/replay-url")"
}

# Requests the path $1; the body goes to $BODY, the output is "<status> <content type>".
request() {
    BODY="$BATS_TEST_TMPDIR/body"
    run curl --noproxy '*' --silent --show-error --output "$BODY" --dump-header "$BATS_TEST_TMPDIR/headers" \
        --write-out '%{http_code} %{content_type}' "$REPLAY_URL$1"
    assert_success
}

# Asserts that the path $1 is answered with the uncompressed response $2.
assert_replayed() {
    require_replay
    request "$1"
    assert_output --regexp '^200 text/xml(;.*)?$'
    run grep -i '^content-encoding:' "$BATS_TEST_TMPDIR/headers"
    assert_output ''
    run cmp "$BODY" "$FIXTURES/$2.xml"
    assert_success
}

assert_not_in_snapshot() {
    request "$1"
    assert_output --regexp '^404 '
    run cat "$BODY"
    assert_output --partial 'not part of the snapshot'
}

# --- criterion 3: the requests of the imports get the stored responses ---

@test "given a snapshot, when the hits of the target scenario are requested, then the stored response is returned unchanged" {
    assert_replayed "$TARGET_SCENARIO&RESULTTYPE=hits" zielszenario.hits
}

@test "given a snapshot, when the features of the target scenario are requested, then the stored response is returned unchanged" {
    assert_replayed "$TARGET_SCENARIO" zielszenario.features
}

@test "given a snapshot, when the hits of the addresses are requested, then the stored response is returned unchanged" {
    assert_replayed "$ADDRESSES&RESULTTYPE=hits" hauskoordinaten.hits
}

@test "given a snapshot, when the features of the addresses are requested, then the stored response is returned unchanged" {
    assert_replayed "$ADDRESSES" hauskoordinaten.features
}

@test "given a snapshot, when the hits of the boroughs are requested, then the stored response is returned unchanged" {
    assert_replayed "$BOROUGHS&RESULTTYPE=hits" regierungsbezirke.hits
}

@test "given a snapshot, when the features of the boroughs are requested, then the stored response is returned unchanged" {
    assert_replayed "$BOROUGHS" regierungsbezirke.features
}

@test "given a snapshot, when the hits of the solar potential are requested, then the stored response is returned unchanged" {
    assert_replayed "$SOLAR&RESULTTYPE=hits" gebaeude.hits
}

@test "given a snapshot, when the features of the solar potential are requested, then the stored response is returned unchanged" {
    assert_replayed "$SOLAR" gebaeude.features
}

@test "given a snapshot, when the hits of the roof sides are requested, then the stored response is returned unchanged" {
    assert_replayed "$ROOF_SIDES&RESULTTYPE=hits" dachseiten.hits
}

@test "given a snapshot, when the features of the roof sides are requested, then the stored response is returned unchanged" {
    assert_replayed "$ROOF_SIDES" dachseiten.features
}

@test "given the manifest of the create script, when its request URLs are sent to the replay, then each returns its file" {
    require_replay
    local name path count=0
    while read -r name path; do
        assert_replayed "$path" "${name%.xml.gz}"
        count=$((count + 1))
    done < <(node -e '
        const { sources } = JSON.parse(require("node:fs").readFileSync(process.argv[1], "utf8"))
        for (const { name, url } of sources.flatMap((source) => source.files)) {
          console.log(name, url.replace("https://geodienste.hamburg.de", ""))
        }
    ' "$SNAPSHOT/manifest.json")
    assert_equal "$count" 10
}

# --- criterion 3: anything else fails clearly instead of returning outdated data ---

@test "given a snapshot, when an unknown layer is requested, then the replay answers 404 with a clear message" {
    require_replay
    assert_not_in_snapshot '/HH_WFS_DOG?SERVICE=WFS&VERSION=2.0.0&REQUEST=GetFeature&TYPENAMES=dog%3AStrassen'
}

@test "given a snapshot, when an unknown path is requested, then the replay answers 404 with a clear message" {
    require_replay
    assert_not_in_snapshot '/'
    assert_not_in_snapshot "/wfs_unknown?${TARGET_SCENARIO#*\?}"
    assert_not_in_snapshot '/zielszenario.hits.xml.gz'
}

@test "given a snapshot, when other properties are requested, then the replay answers 404 with a clear message" {
    require_replay
    assert_not_in_snapshot "$ADDRESSES%2Cdog%3Aland"
    assert_not_in_snapshot "${ADDRESSES%\%2C*}"
    assert_not_in_snapshot "${BOROUGHS%&PROPERTYNAME=*}"
    assert_not_in_snapshot "$TARGET_SCENARIO&PROPERTYNAME=de.hh.up%3Agebietseinheit"
    assert_not_in_snapshot "${SOLAR%&PROPERTYNAME=*}"
    assert_not_in_snapshot "$ROOF_SIDES%2Cde.hh.up%3Ageom"
}

@test "given a running replay, when the health check of the override runs in the container, then it succeeds" {
    require_replay
    local command
    # The Compose configuration prints a dollar sign as two.
    command="$(query_override '(([kind, ...args]) =>
        kind === "CMD-SHELL" ? args[0] : args.map((arg) => JSON.stringify(arg)).join(" "))(
        config.services["hamburg-snapshot"].healthcheck.test).replaceAll("$$", "$")')"

    run docker exec "$(cat "$BATS_FILE_TMPDIR/container")" sh -c "$command"

    assert_success
}

# --- criterion 3: the override points the imports to the replay ---

@test "given the override, when the configuration is read, then the Hamburg base URLs of the snapshot point to the replay" {
    run query_override 'config.services.import.environment.MYHEATPLAN_IMPORT_HAMBURG_WFS_BASEURL'
    assert_success
    assert_output 'http://hamburg-snapshot/wfs_zielszenario_kwp'

    run query_override 'config.services.import.environment.MYHEATPLAN_IMPORT_HAMBURGADDRESSES_WFS_BASEURL'
    assert_success
    assert_output 'http://hamburg-snapshot/HH_WFS_DOG'

    run query_override 'config.services.import.environment.MYHEATPLAN_IMPORT_HAMBURGSOLARPOTENTIAL_WFS_BASEURL'
    assert_success
    assert_output 'http://hamburg-snapshot/wfs_solarpotenzialanalyse'
}

@test "given the override, when the configuration is read, then the import waits for the replay, the database and the API" {
    run query_override 'Object.entries(config.services.import.depends_on)
        .map(([service, { condition }]) => service + " " + condition).sort()'

    assert_success
    assert_output '["api service_healthy","db service_healthy","hamburg-snapshot service_healthy"]'
}

@test "given the override, when the configuration is read, then the replay runs a pinned nginx in the profile import without a host port" {
    run query_override 'config.services["hamburg-snapshot"].image'
    assert_success
    assert_output --regexp '^nginx:1\.29\.[0-9]+-alpine$'

    run query_override '(({ profiles, ports = [] }) => ({ profiles, ports }))(config.services["hamburg-snapshot"])'
    assert_success
    assert_output '{"profiles":["import"],"ports":[]}'
}

@test "given the override, when the configuration is read, then the snapshot and the nginx configuration are mounted read-only" {
    run query_override 'config.services["hamburg-snapshot"].volumes
        .map(({ source, target, read_only }) => [source, target, read_only].join(" ")).sort().join("\n")'

    assert_success
    assert_line "$SNAPSHOT /snapshot true"
    assert_line "$REPOSITORY/scripts/hamburg-snapshot/nginx.conf /etc/nginx/conf.d/default.conf true"
}

@test "given no snapshot directory, when the override is used, then Compose fails and names the missing variable" {
    unset HAMBURG_SNAPSHOT_DIR

    run compose -f docker-compose.yml -f scripts/hamburg-snapshot/compose.yml --profile import config

    assert_failure
    assert_output --partial 'HAMBURG_SNAPSHOT_DIR'
}

# --- criterion 4: without the override the imports read the live WFS ---

@test "given no override, when the configuration is read, then it contains neither the replay nor a Hamburg base URL" {
    run compose --profile import config

    assert_success
    assert_output --partial 'SPRING_DATASOURCE_URL'
    refute_output --partial 'hamburg-snapshot'
    refute_output --regexp 'MYHEATPLAN_IMPORT_HAMBURG'
}
