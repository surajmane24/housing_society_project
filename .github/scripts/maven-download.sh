#!/usr/bin/env bash
# B-078: downloads everything the backend build needs (Maven itself, dependencies, plugins, the test runner) BEFORE any test starts, so
# that the test steps can run with "-o" (offline). Tried at most 3 times, because Maven Central sometimes answers 429. No test runs here:
# the test runner starts (that is what downloads it) and is asked for a tag that no test has. The test steps themselves are never repeated.
# Run it in the folder backend. MVN: another wrapper command (Git Bash on Windows: MVN=./mvnw.cmd).
set -uo pipefail
MVN="${MVN:-./mvnw}"

download() {
  "$MVN" -B -ntp verify -Djacoco.skip=true -Dgroups=download-only-no-test-has-this-tag "$@" &&
    "$MVN" -B -ntp -q org.cyclonedx:cyclonedx-maven-plugin:2.9.1:makeAggregateBom -DoutputFormat=json \
      -DoutputDirectory=target/sbom -DincludeTestScope=false "$@"
}

for try in 1 2 3; do
  echo "Download of the build dependencies, try $try of 3"
  if download "$@"; then
    exit 0
  fi
  if [ "$try" -lt 3 ]; then
    pause=$((try * 30))
    echo "::warning::the download of the build dependencies failed (try $try of 3), next try in $pause seconds"
    sleep "$pause"
  fi
done
echo "::error::the build dependencies could not be downloaded in 3 tries; no test was run"
exit 1
