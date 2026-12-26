#!/bin/bash
# be.sh [docker run arguments]   starts the server of LOAD_JAR in a container with LOAD_MEMORY MB and waits until it answers
. "$(dirname "$0")/env.sh"
N=$LOAD_PROJECT-be
docker rm -f "$N" > /dev/null 2>&1
ARENAS=()
[ -n "$LOAD_ARENAS" ] && ARENAS=(-e "MALLOC_ARENA_MAX=$LOAD_ARENAS") # LOAD_ARENAS= (empty): the control run without the variable
# profile local, so the login codes go to Mailpit; many logins come from one address, so that limit is higher here
docker run -d --log-opt max-size=900m --log-opt max-file=3 --name "$N" --network "${LOAD_PROJECT}_default" --cpus "$LOAD_CPUS" \
  --memory "${LOAD_MEMORY}m" --memory-swap "${LOAD_MEMORY}m" -p "127.0.0.1:$LOAD_API_PORT:8080" -v "$(win "$LOAD_JAR"):/app/hsp.jar:ro" \
  -e SPRING_PROFILES_ACTIVE=local -e DB_URL="jdbc:postgresql://postgres:5432/$POSTGRES_DB" -e DB_USERNAME -e DB_PASSWORD \
  -e DB_OWNER_USERNAME="$POSTGRES_USER" -e DB_OWNER_PASSWORD="$POSTGRES_PASSWORD" -e MAIL_HOST=mailpit -e MAIL_SMTP_PORT=1025 \
  -e S3_ENDPOINT=http://s3:8333 -e S3_BUCKET=hsp-load -e S3_ACCESS_KEY -e S3_SECRET_KEY -e HSP_CORS_ALLOWED_ORIGINS=http://localhost:3999 \
  -e HSP_WEB_APP_URL=http://localhost:3999 "${ARENAS[@]}" "$@" eclipse-temurin:21-jre \
  java "-Xmx${LOAD_HEAP}m" "-Xms${LOAD_HEAP}m" -XX:+AlwaysPreTouch -jar /app/hsp.jar --hsp.auth.codes-per-address-hour=1000 > /dev/null || exit 1
for i in $(seq 1 150); do
  curl -sf "$LOAD_API/actuator/health" > /dev/null && { echo "up after ${i}s"; exit 0; }
  sleep 1
done
docker logs --tail 30 "$N"
exit 1
