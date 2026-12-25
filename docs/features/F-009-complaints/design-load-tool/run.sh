#!/bin/bash
# run.sh <label> <seconds> [accepted pictures at least]   (the server is already up)
S="$(cd "$(dirname "$0")" && pwd)"; export MSYS_NO_PATHCONV=1; cd $S
docker exec hspsec-be sh -c 'while :; do echo "$(date +%s) $(grep -E "^(anon|file) " /sys/fs/cgroup/memory.stat | tr "\n" " ") cur $(cat /sys/fs/cgroup/memory.current) peak $(cat /sys/fs/cgroup/memory.peak) $(grep "^oom_kill " /sys/fs/cgroup/memory.events) http $(cat /proc/1/task/*/comm 2>/dev/null | grep -c ^http-nio) threads $(ls /proc/1/task | wc -l)"; sleep 5; done' > $1.mem 2>&1 &
docker exec hspsec-postgres-1 sh -c "echo \"update stored_file set created_at = created_at - interval '13 hours' where created_at > now() - interval '12 hours' \\watch 2\" | psql -q -U hsp -d hsp_sec" > $1.age 2>&1 & A=$!
docker exec hspsec-postgres-1 psql -q -U hsp -d hsp_sec -c "DELETE FROM login_code; DELETE FROM login_failure"
java -Xmx300m -cp gen Load http://127.0.0.1:38080 http://127.0.0.1:38025 $2 +919000000101,+919000000113 ${3:-0} > $1.load 2>&1
docker inspect hspsec-be --format 'running={{.State.Running}} oomkilled={{.State.OOMKilled}} exit={{.State.ExitCode}} started={{.State.StartedAt}} finished={{.State.FinishedAt}} env={{range .Config.Env}}{{println .}}{{end}}' | grep -E 'running|MALLOC' > $1.state
docker exec hspsec-be cat /sys/fs/cgroup/memory.events >> $1.state 2>&1
docker exec hspsec-postgres-1 pkill psql; cat $1.state; tail -25 $1.load
