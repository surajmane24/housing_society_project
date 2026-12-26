#!/bin/bash
# seed.sh   makes the accounts of LOAD_ACCOUNTS_* in the tool's own database (after the first be.sh, which makes the tables). Invented people:
# one society; a Society Admin per number for expenses and notices, an owner with a flat of his own per number for complaints. Safe to run again.
set -euo pipefail
. "$(dirname "$0")/env.sh"
seed() { # seed <role> <ranges>
  for range in ${2//,/ }; do
    docker exec -i "$LOAD_PROJECT-postgres-1" psql -q -v ON_ERROR_STOP=1 -v role="$1" -v first="${range%-*}" -v last="${range#*-}" -U "$POSTGRES_USER" -d "$POSTGRES_DB" < "$HERE/seed.sql"
  done
}
seed SOCIETY_ADMIN "$LOAD_ACCOUNTS_EXPENSES,$LOAD_ACCOUNTS_NOTICES"
seed OWNER "$LOAD_ACCOUNTS_COMPLAINTS"
