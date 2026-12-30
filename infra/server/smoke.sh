#!/usr/bin/env bash
# B-004, B-030 (ADR-019): starts the server definition for a test, on this computer only: own names (hsp-servertest), own ports (127.0.0.1:18080 and 18443), a
# certificate of its own, invented values, a mail catcher and a local file store. Checks what no other test can see and removes everything it started.
# It needs about 4 GB of memory, the jar in backend/target and the web app built with HSP_WEB_STANDALONE=1 (README, "Server").
# NOT part of it, and never to be reported as run: a real server, a real domain, a certificate of a public authority.
set -uo pipefail
export MSYS_NO_PATHCONV=1
cd "$(dirname "$0")" || exit 1

P=hsp-servertest
FRONT=app.hsp-servertest.localhost
BACK=api.hsp-servertest.localhost
MOBILE=9000000901
WORK=$(mktemp -d .smoke-work.XXXXXX) # here and not in /tmp: Docker on Windows does not know that folder
FAILED=0
dc() { docker compose --env-file .env.smoke -f compose.yaml -f compose.smoke.yaml "$@"; }
ok() { echo "ok      $1"; }
bad() { echo "FAILED  $1${2:+: $2}"; FAILED=1; }
# is <what> <expected> <actual>
is() { if [ "$2" = "$3" ]; then ok "$1"; else bad "$1" "expected '$2', got '$3'"; fi; }
has() { case "$3" in *"$2"*) ok "$1" ;; *) bad "$1" "no '$2'" ;; esac; }
hasnot() { case "$3" in *"$2"*) bad "$1" ;; *) ok "$1" ;; esac; }
web() { curl -sS --ssl-no-revoke --max-time 30 --cacert "$WORK/root.crt" --resolve "$FRONT:18443:127.0.0.1" --resolve "$BACK:18443:127.0.0.1" "$@"; }
code_of() { web -o /dev/null -w '%{http_code}' "$@"; }
sql() { dc exec -T db psql -U postgres -d hsp -Atc "$1" | tr -d '\r'; }
owner_password=$(sed -n 's/^DB_OWNER_PASSWORD=//p' .env.smoke)

if [ -n "$(docker ps -aq --filter "label=com.docker.compose.project=$P")" ]; then
  echo "A test $P is there already. Is it running somewhere else? If not: docker compose -p $P down -v"; exit 1
fi
ls ../../backend/target/hsp-backend-*.jar ../../web/.next/standalone/web/server.js > /dev/null || { echo "Build the jar and the web app first, see README, \"Server\""; exit 1; }

finish() {
  if [ "$FAILED" != 0 ]; then dc ps -a; for s in proxy api migrate db scan; do echo "--- $s"; dc logs --no-color --tail 40 "$s" 2>&1; done; fi
  dc --profile db --profile scan down -v --remove-orphans > /dev/null 2>&1
  docker image rm hsp-api:servertest hsp-web:servertest > /dev/null 2>&1
  rm -rf "$WORK"
  is "everything that was started is gone" "" "$(docker ps -aq --filter "label=com.docker.compose.project=$P"; docker volume ls -q --filter "label=com.docker.compose.project=$P"; docker network ls -q --filter "label=com.docker.compose.project=$P")"
  if [ "$FAILED" = 0 ]; then echo "The server definition works. Not run: a real server, a real domain, a public certificate."; else echo "The test of the server definition FAILED"; fi
  exit "$FAILED"
}
trap finish EXIT

dc build -q || { bad "build the images"; exit; }

# ---- the migration is a step of its own (AC-B030.1 to .4) ----
dc up -d --wait db > /dev/null 2>&1 || { bad "start the database"; exit; }
is "an application before the step ends with an error" 1 "$(dc run --rm --no-deps -T api > "$WORK/early.log" 2>&1; echo $?)"
has "and says why in one line" "The database is empty, this version needs V" "$(cat "$WORK/early.log")"
is "and changed nothing" 0 "$(sql "select count(*) from pg_tables where schemaname in ('public', 'hsp_rls')")"
dc up -d --wait > "$WORK/up.log" 2>&1 || { cat "$WORK/up.log"; bad "start everything"; exit; }
ok "everything is up and healthy"
has "the step migrated" "Migration done. The database was empty" "$(dc logs --no-color migrate)"
is "the owner of the tables is no superuser" "f" "$(sql "select bool_or(rolsuper) from pg_roles where rolname in ('hsp_owner', 'hsp_app')")"
is "and owns every table" "hsp_owner" "$(sql "select distinct tableowner from pg_tables where schemaname in ('public', 'hsp_rls')")"
is "errors of the database are logged without values" "terse" "$(sql "show log_error_verbosity")"

api=$(dc ps -q api)
hasnot "no owner password in the settings of the running application" "$owner_password" "$(docker inspect "$api")"
environment=$(docker exec "$api" cat /proc/1/environ | tr '\0' '\n')
has "(the environment of the process can be read)" "HSP_DB_MIGRATE_AT_START=false" "$environment"
hasnot "no owner password in the environment of the process" "$owner_password" "$environment"
hasnot "and no owner name" "DB_OWNER" "$environment"

data_key=$(sed -n 's/^HSP_DATA_KEY=//p' .env.smoke)
has "the application has the data key" "HSP_DATA_KEY=$data_key" "$environment"
hasnot "the step that migrates does not have it" "$data_key" "$(docker inspect "$(dc ps -aq migrate)")"
hasnot "the key is in no line of the log" "$data_key" "$(dc logs --no-color 2>&1)"
rekey() { dc run --rm --no-deps -T "$@" api rekey-data 2>&1; echo "code $?"; }
answer=$(rekey)
has "the command rekey-data works" "Done. 0 stored push tokens" "$answer"
has "and ends well" "code 0" "$answer"

# ---- memory and restart (AC-B004.16) ----
limit=$(docker inspect -f '{{.HostConfig.Memory}}' "$api")
heap=$(docker exec "$api" java -XX:+PrintFlagsFinal -version 2>&1 | awk '$2 == "MaxHeapSize" {print $4}')
has "-Xmx is set by hand" "-Xmx" "$environment"
if [ "$((limit / 1048576))" -ge "$((heap / 1048576 + 1200))" ]; then ok "memory limit $((limit / 1048576)) MB for a heap of $((heap / 1048576)) MB"; else bad "memory limit" "$limit for a heap of $heap"; fi
is "no swap on top" "$limit" "$(docker inspect -f '{{.HostConfig.MemorySwap}}' "$api")"
has "MALLOC_ARENA_MAX=2" "MALLOC_ARENA_MAX=2" "$environment"

# ---- only the proxy is reachable (AC-B004.12, .13) ----
is "only the proxy has ports outside" "proxy" "$(for c in $(dc ps -q); do docker inspect -f '{{if .HostConfig.PortBindings}}{{index .Config.Labels "com.docker.compose.service"}}{{end}}' "$c"; done | sed '/^$/d')"
dc cp proxy:/data/caddy/pki/authorities/local/root.crt "$WORK/root.crt" > /dev/null 2>&1 || bad "the certificate of the test"
headers=$(web -D - -o /dev/null "https://$FRONT:18443/login")
has "the web app answers over HTTPS" " 200" "$headers"
has "with HSTS" "max-age=31536000" "$(grep -i '^strict-transport-security' <<< "$headers")"
has "and may call the API" "https://$BACK:18443" "$(grep -i '^content-security-policy' <<< "$headers")"
is "plain HTTP sends a page to HTTPS" 308 "$(curl -s -o /dev/null -w '%{http_code}' --resolve "$FRONT:18080:127.0.0.1" "http://$FRONT:18080/login")"
is "plain HTTP takes no data" 403 "$(curl -s -o /dev/null -w '%{http_code}' --resolve "$BACK:18080:127.0.0.1" -H 'Content-Type: application/json' -d '{}' "http://$BACK:18080/api/v1/auth/otp")"
is "the addresses for the operator are not there" 404 "$(code_of "https://$BACK:18443/actuator/health")"

# ---- sizes, also with HTTP/2 (AC-B004.18) ----
head -c 65537 /dev/zero | tr '\0' ' ' > "$WORK/large.json"
for version in --http1.1 --http2; do
  is "too large a body is refused ($version)" 413 "$(code_of "$version" -H 'Content-Type: application/json' --data-binary "@$WORK/large.json" "https://$BACK:18443/api/v1/auth/otp")"
  is "a body without its length is refused ($version)" 411 "$(code_of "$version" -H 'Content-Type: application/json' -X POST -T - "https://$BACK:18443/api/v1/auth/otp" < "$WORK/large.json")"
done

# ---- an operator command, and a login through the proxy ----
dc run --rm --no-deps -T -e HSP_SETUP_SOCIETY_NAME="Green Meadows Society" -e HSP_SETUP_ADMIN_NAME="Asha Patil" -e HSP_SETUP_ADMIN_MOBILE=$MOBILE \
  -e HSP_SETUP_ADMIN_EMAIL=admin@hsp.test api setup > "$WORK/setup.log" 2>&1 && ok "the command setup works" || { bad "the command setup"; tail -5 "$WORK/setup.log"; }
answer=$(web -H 'Content-Type: application/json' -H 'X-Forwarded-For: 203.0.113.1' -d "{\"mobile\":\"$MOBILE\"}" "https://$BACK:18443/api/v1/auth/otp")
request=$(sed -n 's/.*"codeRequestId":"\([^"]*\)".*/\1/p' <<< "$answer")
code=
for _ in $(seq 1 20); do
  code=$(dc exec -T mailpit wget -qO- "http://127.0.0.1:8025/api/v1/search?query=to:admin@hsp.test" 2> /dev/null | grep -oE '\b[0-9]{6}\b' | head -1)
  [ -n "$code" ] && break
  sleep 1
done
login=$(web -D - -H 'Content-Type: application/json' -H "Origin: https://$FRONT:18443" -d "{\"codeRequestId\":\"$request\",\"mobile\":\"$MOBILE\",\"code\":\"$code\",\"client\":\"WEB\"}" "https://$BACK:18443/api/v1/auth/login")
has "a login with the code of the mail" '"accessToken"' "$login"
has "its cookie goes over HTTPS only" "Secure" "$(grep -i '^set-cookie: hsp_refresh' <<< "$login")"

# ---- slow callers wait at the proxy (SEC-G1-1); the rest: ProxyIT, ProxyLimitsIT ----
token=$(sed -n 's/.*"accessToken":"\([^"]*\)".*/\1/p' <<< "$login")
# "System status" of the apps (B-104): with a login it says one word, without one nothing
is "the system status answers a login" '{"status":"UP"} 200' "$(web -w ' %{http_code}' -H "Authorization: Bearer $token" "https://$BACK:18443/api/v1/status")"
is "and nobody else" 401 "$(code_of "https://$BACK:18443/api/v1/status")"
# 403 comes from the API: this person has not confirmed his invitation yet
is "a file reaches the API by its own name" 403 "$(code_of -H "Authorization: Bearer $token" -F 'file=x;filename=a.pdf' "https://$BACK:18443/api/v1/notice-files")"
is "a download too" 403 "$(code_of -H "Authorization: Bearer $token" "https://$BACK:18443/api/v1/expenses/$request/files/$request")"
is "with 250 slow callers others are answered at once" "401 401 401" "$(dc exec -T web node -e "
const tls = require('tls'), host = '$BACK';
const call = (head, then) => { const s = tls.connect({ host: 'proxy', port: 443, servername: host, rejectUnauthorized: false }, () => s.write(head)); s.on('error', () => {}); s.once('data', then); return s; };
const other = () => new Promise((done) => { call('GET /api/v1/me HTTP/1.1\r\nHost: ' + host + '\r\nConnection: close\r\n\r\n', (d) => done(String(d).slice(9, 12))); setTimeout(() => done('late'), 3000); });
(async () => {
  for (let i = 0; i < 250; i++) call('POST /api/v1/auth/otp HTTP/1.1\r\nHost: ' + host + '\r\nContent-Type: application/json\r\nContent-Length: 100\r\n\r\n{', () => {});
  await new Promise((go) => setTimeout(go, 3000));
  console.log([await other(), await other(), await other()].join(' '));
  process.exit();
})()" | tr -d '\r')"

# ---- the virus check of PDFs through the proxy (AC-B065.1 to .3); the rest: ClamAvScannerIT, FileScanIT ----
version=$(web -H "Authorization: Bearer $token" "https://$BACK:18443/api/v1/me" | sed -n 's/.*"version":\([0-9]*\).*/\1/p')
is "the person confirms his invitation" 200 "$(code_of -X POST -H "Authorization: Bearer $token" -H 'Content-Type: application/json' -d "{\"name\":\"Asha Patil\",\"language\":\"en\",\"version\":$version}" "https://$BACK:18443/api/v1/me/activation")"
pdf() { printf '%%PDF-1.4\n1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n2 0 obj\n<< /Type /Pages /Kids [] /Count 0 >>\nendobj\n3 0 obj\n<< /Type /EmbeddedFile /Length %s >>\nstream\n%s\nendstream\nendobj\ntrailer\n<< /Root 1 0 R >>\n%%%%EOF\n' "${#1}" "$1"; }
send_file() { web -w '\n%{http_code}' -H "Authorization: Bearer $token" -F "file=@$1" "https://$BACK:18443/api/v1/notice-files"; }
pdf "nothing special" > "$WORK/clean.pdf"
# the harmless standard test file of virus scanners, put together here so that no file of the repository holds it
part1='X5O!P%@AP[4\PZX54(P^)7CC)7}$EICAR-STANDARD'
pdf "$part1-ANTIVIRUS-TEST-FILE!\$H+H*" > "$WORK/test-file.pdf"
ready=no # new signatures are fetched at the start; while they are loaded a scan waits
for _ in $(seq 1 60); do
  if dc exec -T scan sh -c '! pgrep freshclam > /dev/null && [ "$(echo PING | nc -w 30 127.0.0.1 3310)" = PONG ]'; then ready=yes; break; fi
  sleep 2
done
is "the virus check has its signatures" yes "$ready"
is "a clean PDF is stored" 201 "$(send_file "$WORK/clean.pdf" | tail -1)"
is "after its check" "CLEAN" "$(sql "select string_agg(scan_result, ',') from stored_file where kind = 'PDF'")"
answer=$(send_file "$WORK/test-file.pdf")
is "the test file is refused" 422 "$(tail -1 <<< "$answer")"
has "by the virus check" '"reason":"VIRUS"' "$answer"
is "and is not stored" 1 "$(sql "select count(*) from stored_file")"
has "the image of the check names its version" "ClamAV 1.4" "$(dc exec -T scan clamd --version)"
is "nothing but the application is beside it" "api scan" "$(for c in $(dc ps -q); do docker inspect -f '{{range $n, $x := .NetworkSettings.Networks}}{{if eq $n "hsp-servertest_scan"}}{{index $.Config.Labels "com.docker.compose.service"}}{{end}}{{end}}' "$c"; done | sed '/^$/d' | sort | xargs)"
echo "        memory of the virus check now and at its highest: $(dc exec -T scan sh -c 'echo $(($(cat /sys/fs/cgroup/memory.current) / 1048576)) $(($(cat /sys/fs/cgroup/memory.peak) / 1048576))') MB"
dc stop scan > /dev/null 2>&1
answer=$(send_file "$WORK/clean.pdf")
is "without the check no PDF" 503 "$(tail -1 <<< "$answer")"
has "and the person reads why" '"code":"FILE_SCAN_UNAVAILABLE"' "$answer"
is "the server is healthy without it" "healthy" "$(docker inspect -f '{{.State.Health.Status}}' "$api")"

# ---- the address of the caller (AC-B004.14); every limit: ProxyLimitsIT ----
is "one caller through the proxy is one address" 1 "$(web -o /dev/null -H 'Content-Type: application/json' -H 'X-Forwarded-For: 203.0.113.2' -d '{"mobile":"9000000902"}' "https://$BACK:18443/api/v1/auth/otp"
  sql "select count(distinct address_hash) from login_code")"
dc exec -T web node -e "
(async () => { for (let i = 3; i < 6; i++) await fetch('http://api:8080/api/v1/auth/otp', { method: 'POST',
  headers: { 'Content-Type': 'application/json', 'X-Forwarded-For': '203.0.113.' + i }, body: JSON.stringify({ mobile: '900000090' + i }) }); })()"
is "one caller straight to the port is one address too, whatever it claims" "2 5" "$(sql "select count(distinct address_hash) || ' ' || count(*) from login_code")"

# ---- a killed application comes back by itself ----
docker run --rm --pid=host --entrypoint kill postgres:16.16-alpine -9 "$(docker inspect -f '{{.State.Pid}}' "$api")" || bad "end the process"
back=no
for _ in $(seq 1 60); do
  sleep 3
  if [ "$(docker inspect -f '{{.RestartCount}} {{.State.Health.Status}}' "$api")" = "1 healthy" ]; then back=yes; break; fi
done
is "a killed application is started again" yes "$back"
is "and answers" 200 "$(code_of "https://$FRONT:18443/login")"
is "and works" 401 "$(code_of "https://$BACK:18443/api/v1/me")"

# ---- an ordinary stop ends by itself, inside stop_grace_period (AC-B115.4) ----
dc stop api > /dev/null 2>&1
is "an ordinary stop ends by itself (137: Docker had to end it)" 143 "$(docker inspect -f '{{.State.ExitCode}}' "$api")"
has "after the running requests" "Graceful shutdown complete" "$(dc logs --no-color --tail 60 api)"
