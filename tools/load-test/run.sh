#!/bin/bash
# run.sh <label> <seconds> [accepted pictures at least]   the load itself; the server is up (be.sh) and the accounts exist (seed.sh)
. "$(dirname "$0")/env.sh"
[ $# -ge 2 ] || { sed -n 2p "$0"; exit 2; }
BE=$LOAD_PROJECT-be
cd "$LOAD_OUT" || exit 1
rm -f STOP
docker logs -f "$BE" > "$1.server.log" 2>&1 & # the complete log outside the container from the start on: Docker throws old parts of its own copy away
LOG=$!
echo "start $("$HERE/direct.sh" | tr '\n' ' ')" > "$1.direct" # Java's direct memory, outside the measured time
echo "limit $LOAD_MEMORY" > "$1.limit"
# the sampler: every 5 s one line; every 10 minutes and once after the load the memory areas of the process as a file of their own
docker exec "$BE" sh -c 'rm -rf /tmp/stop /tmp/smaps; mkdir /tmp/smaps; next=0; while [ ! -f /tmp/stop ]; do now=$(date +%s); [ $now -ge $next ] && { cat /proc/1/smaps > /tmp/smaps/$now; next=$((now + 600)); }; echo "$(date +%s) $(grep -E "^(anon|file) " /sys/fs/cgroup/memory.stat | tr "\n" " ") cur $(cat /sys/fs/cgroup/memory.current) peak $(cat /sys/fs/cgroup/memory.peak) $(grep "^oom_kill " /sys/fs/cgroup/memory.events) http $(cat /proc/1/task/*/comm 2>/dev/null | grep -c ^http-nio) threads $(ls /proc/1/task | wc -l)"; sleep 5; done; cat /proc/1/smaps > /tmp/smaps/$(date +%s)' > "$1.mem" 2>&1 &
LOAD_SECONDS=$2 LOAD_MIN_ACCEPTED=${3:-0} java -Xmx300m -cp classes Load > "$1.load" 2>&1
RESULT=$?
docker exec "$BE" touch /tmp/stop # the sampler ends
wait $!
rm -rf "$1.smaps"
docker cp -q "$BE:/tmp/smaps" "$1.smaps" # one file per moment, the name is the second (as in .mem); python smaps.py <files> compares them
echo "end $("$HERE/direct.sh" | tr '\n' ' ')" >> "$1.direct"
sleep 3
kill $LOG
wait $LOG 2> /dev/null
# "started" and "restarts" show that the server is still the one of the start
docker inspect "$BE" --format 'running={{.State.Running}} restarts={{.RestartCount}} oomkilled={{.State.OOMKilled}} exit={{.State.ExitCode}} started={{.State.StartedAt}} finished={{.State.FinishedAt}} env={{range .Config.Env}}{{println .}}{{end}}' | grep -E 'running|MALLOC' > "$1.state"
docker exec "$BE" cat /sys/fs/cgroup/memory.events >> "$1.state" 2>&1
echo "log lines: $(wc -l < "$1.server.log") kept, $(docker logs "$BE" 2>&1 | wc -l) in Docker" >> "$1.state"
echo "OutOfMemoryError in the log: $(grep -c OutOfMemoryError "$1.server.log")" >> "$1.state"
cat "$1.state" "$1.direct"
tail -30 "$1.load"
exit $RESULT
