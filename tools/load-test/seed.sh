#!/bin/bash
# seed.sh   makes the accounts of LOAD_ACCOUNTS_* in the tool's own database (after the first be.sh, which makes the tables). Invented people:
# one society; a Society Admin per number for expenses and notices, an owner with a flat of his own per number for complaints;
# with LOAD_EXPORTS also the people who export and the rows of the largest files. Safe to run again.
set -euo pipefail
. "$(dirname "$0")/env.sh"
seed() { # seed <role> <ranges>
  for range in ${2//,/ }; do
    docker exec -i "$LOAD_PROJECT-postgres-1" psql -q -v ON_ERROR_STOP=1 -v role="$1" -v first="${range%-*}" -v last="${range#*-}" -U "$POSTGRES_USER" -d "$POSTGRES_DB" -1 -f - < "$HERE/seed.sql" # one transaction (V34)
  done
}
seed SOCIETY_ADMIN "$LOAD_ACCOUNTS_EXPENSES,$LOAD_ACCOUNTS_NOTICES"
seed OWNER "$LOAD_ACCOUNTS_COMPLAINTS"
[ "$LOAD_EXPORTS" -eq 0 ] || seed TREASURER,COMMITTEE_MEMBER "$LOAD_ACCOUNTS_EXPORTS" # and the rows of the largest files
