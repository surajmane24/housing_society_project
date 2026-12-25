#!/bin/bash
# everything for run B or the control run: pre.sh ; needs mains power
cd "$(dirname "$0")"
docker start hspt23-postgres-1 hspt23-s3-1 hspt23-mailpit-1; docker rm -f hspt23-be 2>/dev/null; rm -f STOP
