#!/bin/sh
# HSP F-024 (ADR-012 D-7): creates or updates the APPLICATION database role. Idempotent; safe to run again.
# Runs by itself on a NEW volume (docker-entrypoint-initdb.d) and by hand on an existing one: pnpm db:app-role
# (= docker compose exec postgres sh /docker-entrypoint-initdb.d/10-hsp-app-role.sh). Testcontainers and CI use it too.
# The role owns nothing and has no special power; its grants come from the Flyway migration V12.
# No 'set -u': the postgres entrypoint may source this file. LOCAL ONLY default password, see .env.example.
set -e
APP_USER="${HSP_APP_DB_USER:-hsp_app}"
APP_PASSWORD="${HSP_APP_DB_PASSWORD:-}"
if [ -z "$APP_PASSWORD" ]; then
  echo "HSP_APP_DB_PASSWORD is not set" >&2; exit 1
fi
if [ "$APP_USER" = "$POSTGRES_USER" ]; then
  echo "HSP_APP_DB_USER must not be the table owner ($POSTGRES_USER)" >&2; exit 1
fi
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "${POSTGRES_DB:-$POSTGRES_USER}" \
  --set=app_user="$APP_USER" --set=app_password="$APP_PASSWORD" <<'SQL'
SELECT format('CREATE ROLE %I LOGIN', :'app_user')
 WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'app_user') \gexec
SELECT format('ALTER ROLE %I LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS PASSWORD %L',
              :'app_user', :'app_password') \gexec
-- SEC-1: no temporary tables (they could shadow real tables on a pooled connection). V13 does the same for every database.
SELECT format('REVOKE TEMPORARY ON DATABASE %I FROM PUBLIC', current_database()) \gexec
SELECT format('REVOKE TEMPORARY ON DATABASE %I FROM %I', current_database(), :'app_user') \gexec
SQL
echo "HSP application role ${APP_USER} is ready"
