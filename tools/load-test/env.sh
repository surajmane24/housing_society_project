# Settings of the load test, read by every script (". env.sh"). Each one can be set as an environment variable before the start.
# The defaults are own containers and ports, so a run never touches the services of `pnpm infra:up`. The passwords are the published
# LOCAL ONLY values of .env.example.
export MSYS_NO_PATHCONV=1 # Git Bash on Windows: do not change paths inside containers
HERE=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
ROOT=$(cd "$HERE/../.." && pwd)
win() { if command -v cygpath > /dev/null; then cygpath -m "$1"; else echo "$1"; fi; } # a path that docker and java understand

# where pictures, classes and results go: never into the repository
export LOAD_OUT=$(win "${LOAD_OUT:-${TMPDIR:-/tmp}/hsp-load-test}")
export LOAD_PROJECT=${LOAD_PROJECT:-hspload} # name of the compose project; the containers are <project>-postgres-1, <project>-be, ...

export POSTGRES_PORT=${LOAD_POSTGRES_PORT:-48432} S3_API_PORT=${LOAD_S3_PORT:-48900} S3_CONSOLE_PORT=${LOAD_S3_CONSOLE_PORT:-48901}
export MAIL_SMTP_PORT=${LOAD_SMTP_PORT:-48125} MAIL_UI_PORT=${LOAD_MAIL_PORT:-48825} LOAD_API_PORT=${LOAD_API_PORT:-48808}
export POSTGRES_DB=${LOAD_DB:-hsp_load}
export POSTGRES_USER=${LOAD_DB_OWNER:-hsp} POSTGRES_PASSWORD=${LOAD_DB_OWNER_PASSWORD:-hsp_local_only}
export DB_USERNAME=${LOAD_DB_USER:-hsp_app} DB_PASSWORD=${LOAD_DB_PASSWORD:-hsp_app_local_only}
export S3_ACCESS_KEY=${LOAD_S3_ACCESS_KEY:-hsp_local_access} S3_SECRET_KEY=${LOAD_S3_SECRET_KEY:-hsp_local_secret_only}

export LOAD_API=${LOAD_API:-http://127.0.0.1:$LOAD_API_PORT} LOAD_MAILPIT=${LOAD_MAILPIT:-http://127.0.0.1:$MAIL_UI_PORT}
# accounts: one or more ranges "first-last", with commas; seed.sh makes them
export LOAD_ACCOUNTS_EXPENSES=${LOAD_ACCOUNTS_EXPENSES:-9100000001-9100000050}
export LOAD_ACCOUNTS_NOTICES=${LOAD_ACCOUNTS_NOTICES:-9100000101-9100000150}
export LOAD_ACCOUNTS_COMPLAINTS=${LOAD_ACCOUNTS_COMPLAINTS:-9100000201-9100000250} # residents: owners with a flat
export LOAD_EXPORTS=${LOAD_EXPORTS:-0} # threads that ask for the largest Excel and PDF files (F-012 AC-11.10); 2 = as many as the server makes at once
export LOAD_ACCOUNTS_EXPORTS=${LOAD_ACCOUNTS_EXPORTS:-9100000301-9100000340} # Treasurers who are also Committee members; 30 files an hour each

export LOAD_JAR=${LOAD_JAR:-$ROOT/backend/target/hsp-backend-0.1.0-SNAPSHOT.jar}
export LOAD_TEST_CLASSES=${LOAD_TEST_CLASSES:-$ROOT/backend/target/test-classes}
export LOAD_MEMORY=${LOAD_MEMORY:-1712} LOAD_HEAP=${LOAD_HEAP:-512} LOAD_CPUS=${LOAD_CPUS:-6} LOAD_ARENAS=${LOAD_ARENAS-2}
mkdir -p "$LOAD_OUT"
