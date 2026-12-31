#!/usr/bin/env bash
# Reads changed file paths (one per line) from stdin and prints which CI
# areas they touch as key=value lines for $GITHUB_OUTPUT (see ADR-0009).
# The patterns mirror the former on.pull_request.paths filters.
set -euo pipefail

backend=false
frontend=false
docs=false

while IFS= read -r path || [ -n "$path" ]; do
  case "$path" in
    .github/workflows/ci.yml | .github/scripts/detect-changed-areas.sh)
      backend=true
      frontend=true
      docs=true
      ;;
    # api/openapi.json: the backend drift test and the frontend types depend on it (ADR-0013).
    api/*)
      backend=true
      frontend=true
      ;;
  esac
  case "$path" in
    # docs/data-sources.md: the backend tests compare the source licenses with it (#52).
    # scripts/*, basemap/*: the backend workflow checks and tests the scripts (#60, #76).
    backend/* | .github/workflows/backend.yml | docker-compose.yml | docs/data-sources.md | scripts/* | basemap/*) backend=true ;;
    # The backend workflow also checks and tests the publishing of the security review (#209).
    .github/scripts/publish-security-review.sh | .github/workflows/claude-security-review.yml | .github/security-review.schema.json) backend=true ;;
  esac
  case "$path" in
    # docs/data-sources.md: the frontend tests compare the credits on the map with it (#76).
    frontend/* | .github/workflows/frontend.yml | docs/data-sources.md) frontend=true ;;
  esac
  case "$path" in
    *.md | .markdownlint-cli2.yaml | .github/workflows/docs.yml) docs=true ;;
  esac
done

echo "backend=$backend"
echo "frontend=$frontend"
echo "docs=$docs"
