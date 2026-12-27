#!/bin/bash
# up.sh   own PostgreSQL, S3 server and Mailpit, the classes and the pictures. down.sh removes the containers and their data.
set -euo pipefail
. "$(dirname "$0")/env.sh"
docker compose -p "$LOAD_PROJECT" -f "$(win "$ROOT/compose.yaml")" up -d --wait postgres s3 mailpit
cd "$LOAD_OUT"
mkdir -p classes pics
javac -d classes -cp "$(win "$LOAD_TEST_CLASSES")" "$(win "$HERE/Load.java")" "$(win "$HERE/Pics.java")" "$(win "$HERE/HeavyPictures.java")"
if [ ! -f pics/scans50.jpg ]; then
  java -cp "classes$(java -XshowSettings:properties -version 2>&1 | sed -n 's/.*path.separator = //p' | tr -d '\r')$(win "$LOAD_TEST_CLASSES")" Pics
fi
