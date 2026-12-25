#!/bin/bash
# seed.sh   makes the accounts of LOAD_ACCOUNTS_* in the tool's own database (after the first be.sh, which makes the tables). Invented people:
# one society and one Society Admin per number, who may enter expenses and notices. Safe to run again.
set -euo pipefail
. "$(dirname "$0")/env.sh"
for range in $(echo "$LOAD_ACCOUNTS_EXPENSES,$LOAD_ACCOUNTS_NOTICES" | tr ',' ' '); do
  docker exec -i "$LOAD_PROJECT-postgres-1" psql -q -v ON_ERROR_STOP=1 -v first="${range%-*}" -v last="${range#*-}" -U "$POSTGRES_USER" -d "$POSTGRES_DB" < "$HERE/seed.sql"
done
