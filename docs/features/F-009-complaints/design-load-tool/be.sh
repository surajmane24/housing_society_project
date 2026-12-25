#!/bin/bash
# be.sh <container memory MB> [extra docker -e args...]
S="$(cd "$(dirname "$0")" && pwd)"; export MSYS_NO_PATHCONV=1
M=$1; shift; N=hspt23-be; docker rm -f $N >/dev/null 2>&1
docker run -d --log-opt max-size=900m --log-opt max-file=2 --name $N --network hspt23_default --cpus 6 --memory ${M}m --memory-swap ${M}m -p 127.0.0.1:48080:8080 -v "$(cygpath -m $S/copy/backend/target/hsp-backend-0.1.0-SNAPSHOT.jar):/app/hsp.jar:ro" \
 -e SPRING_PROFILES_ACTIVE=local -e DB_URL=jdbc:postgresql://postgres:5432/hsp_t23 -e DB_USERNAME=hsp_app -e DB_PASSWORD=hsp_app_local_only -e DB_OWNER_USERNAME=hsp -e DB_OWNER_PASSWORD=hsp_local_only \
 -e MAIL_HOST=mailpit -e MAIL_SMTP_PORT=1025 -e S3_ENDPOINT=http://s3:8333 -e S3_BUCKET=hsp-t23 -e HSP_CORS_ALLOWED_ORIGINS=http://localhost:43000 -e HSP_WEB_APP_URL=http://localhost:43000 "$@" \
 eclipse-temurin:21-jre java -Xmx512m -Xms512m -XX:+AlwaysPreTouch -jar /app/hsp.jar $CMD >/dev/null
[ -n "$CMD" ] && exit
for i in $(seq 1 150); do curl -sf http://localhost:48080/actuator/health >/dev/null && { echo "up after ${i}s"; exit 0; }; sleep 1; done; docker logs --tail 30 $N; exit 1
