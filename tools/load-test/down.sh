#!/bin/bash
# down.sh   stops and removes what up.sh and be.sh made, with the data; the results in LOAD_OUT stay
. "$(dirname "$0")/env.sh"
docker rm -f "$LOAD_PROJECT-be" > /dev/null 2>&1
docker compose -p "$LOAD_PROJECT" -f "$(win "$ROOT/compose.yaml")" down -v
