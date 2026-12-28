#!/bin/sh
# HSP B-030 (ADR-019): creates or updates the OWNER of the tables on a server, a role without superuser rights. Only the step "migrate" logs in as this role.
# Runs by itself on a NEW volume, before 10-hsp-app-role.sh. By hand on an existing server: as the database administrator, then run 10-hsp-app-role.sh too.
# Idempotent. No 'set -u': the postgres entrypoint may source this file.
set -e
if [ -z "$DB_OWNER_USERNAME" ] || [ -z "$DB_OWNER_PASSWORD" ]; then
  echo "DB_OWNER_USERNAME and DB_OWNER_PASSWORD are not set" >&2; exit 1
fi
if [ "$DB_OWNER_USERNAME" = "$POSTGRES_USER" ]; then
  echo "DB_OWNER_USERNAME must not be the administrator of the database" >&2; exit 1
fi
if [ "$DB_OWNER_USERNAME" = "${HSP_APP_DB_USER:-hsp_app}" ]; then
  echo "DB_OWNER_USERNAME must not be the user of the application" >&2; exit 1
fi
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "${POSTGRES_DB:-$POSTGRES_USER}" \
  --set=owner="$DB_OWNER_USERNAME" --set=owner_password="$DB_OWNER_PASSWORD" <<'SQL'
SELECT format('CREATE ROLE %I LOGIN', :'owner')
 WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'owner') \gexec
SELECT format('ALTER ROLE %I LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS PASSWORD %L', :'owner', :'owner_password') \gexec
-- the owner of the database may create the tables in the schema public (PostgreSQL 15 and newer) and nobody else has to be asked
SELECT format('ALTER DATABASE %I OWNER TO %I', current_database(), :'owner') \gexec
SQL
echo "HSP owner role ${DB_OWNER_USERNAME} is ready"
