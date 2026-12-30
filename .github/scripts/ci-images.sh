#!/usr/bin/env bash
# B-025: fetches the container images of CI from public mirrors, because Docker Hub limits downloads without an account (401 / 429).
# No account and no secret. Every image is asked for by its digest, so a mirror can only deliver exactly the image of Docker Hub, and then
# gets its usual name: compose.yaml and the tests find it on the machine and download nothing. Up to 3 rounds over the two sources.
# After raising a version (compose.yaml, infra/server, TestImages, MailpitSupport, or Testcontainers for ryuk) change the line here too; the digest is
# shown by:  docker buildx imagetools inspect <name>
# Usage: ci-images.sh <short name>...        e.g. ci-images.sh postgres s3 mailpit
#        ci-images.sh --check <Maven log>    red if a test downloaded an image itself
set -uo pipefail

# short name | usual name | digest | source 1 | source 2
IMAGES='
postgres|postgres:16.16-alpine|sha256:e7642ac3e515e24afb33f63eb6a21f3326e4c0ae6110129f5ef206ee48502c93|mirror.gcr.io/library/postgres|public.ecr.aws/docker/library/postgres
s3|chrislusf/seaweedfs:4.57|sha256:ac75168c58bd25cb9a01ae7e41647373c53a20894ed5696f3aa2d17f12a29e6f|mirror.gcr.io/chrislusf/seaweedfs|ghcr.io/chrislusf/seaweedfs
mailpit|axllent/mailpit:v1.34.1|sha256:1c0beb8db617aa61841cfcbb166529a6c246f606059038e3b0bf08d609fbfb3d|mirror.gcr.io/axllent/mailpit|ghcr.io/axllent/mailpit
ryuk|testcontainers/ryuk:0.14.0|sha256:7c1a8a9a47c780ed0f983770a662f80deb115d95cce3e2daa3d12115b8cd28f0|mirror.gcr.io/testcontainers/ryuk|docker.io/testcontainers/ryuk
caddy|caddy:2.11.9-alpine|sha256:003a97808e781aa9f7e75cc2f43d34d461099031faf5e20faefb9f61126836f0|mirror.gcr.io/library/caddy|public.ecr.aws/docker/library/caddy
temurin|eclipse-temurin:21.0.13.1_2-jre|sha256:29a28010cbba870b62ada5c495c258393aef8476c9ba886059de4901024bbd6b|mirror.gcr.io/library/eclipse-temurin|public.ecr.aws/docker/library/eclipse-temurin
scan|clamav/clamav:1.4.7|sha256:e52e6f2993b54546561fc1f574e5ceba98c05f1b09fc74471f54297cabb3f89b|mirror.gcr.io/clamav/clamav|docker.io/clamav/clamav
node|node:24.24.0-slim|sha256:57701ab7c5e907b8a28c043c4ae5dad66156fc2016bc05602f07d688cf2c0202|mirror.gcr.io/library/node|public.ecr.aws/docker/library/node
'

fetch() {
  local short="$1" line name digest first second source try
  line=$(grep "^$short|" <<< "$IMAGES") || { echo "::error::ci-images.sh knows no image '$short'"; return 1; }
  IFS='|' read -r _ name digest first second <<< "$line"
  for try in 1 2 3; do
    for source in "$first" "$second"; do
      if docker pull -q "$source@$digest" && docker tag "$source@$digest" "$name"; then
        echo "$name = $digest from $source (round $try)"
        return 0
      fi
      echo "::warning::$name could not be fetched from $source (round $try of 3)"
    done
    if [ "$try" -lt 3 ]; then sleep $((try * 20)); fi
  done
  echo "::error::$name could not be fetched in 3 rounds; no test was run"
  return 1
}

if [ "${1:-}" = --check ]; then
  [ -f "${2:-}" ] || { echo "::error::ci-images.sh: no log '${2:-}'"; exit 1; }
  if grep -a "Pulling docker image" "$2"; then
    echo "::error::a test downloaded an image itself. Add it, or its new version, to .github/scripts/ci-images.sh."
    exit 1
  fi
  echo "No test downloaded an image itself"
  exit 0
fi

for image in "$@"; do
  fetch "$image" || exit 1
done
