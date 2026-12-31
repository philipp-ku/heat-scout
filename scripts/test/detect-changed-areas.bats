#!/usr/bin/env bats
# Tests of .github/scripts/detect-changed-areas.sh for the files of the security review (#209).
# The backend workflow runs the Bats tests, so a change to these files must start it.

load '../node_modules/bats-support/load'
load '../node_modules/bats-assert/load'

setup() {
    SCRIPT="$BATS_TEST_DIRNAME/../../.github/scripts/detect-changed-areas.sh"
}

@test "given a change to the publishing script, when the areas are detected, then the backend job runs" {
    run "$SCRIPT" <<<'.github/scripts/publish-security-review.sh'

    assert_success
    assert_line 'backend=true'
}

@test "given a change to the security review workflow, when the areas are detected, then the backend job runs" {
    run "$SCRIPT" <<<'.github/workflows/claude-security-review.yml'

    assert_success
    assert_line 'backend=true'
}

@test "given a change to the result schema, when the areas are detected, then the backend job runs" {
    run "$SCRIPT" <<<'.github/security-review.schema.json'

    assert_success
    assert_line 'backend=true'
}
