#!/usr/bin/env bash
# After a failed Maven run: the errors of the log and of the test reports as annotations of the run. Run it in the folder backend.
if [ -f mvn.log ]; then
  echo "::error::$(grep -a '\[ERROR\]' mvn.log | head -c 1800 | tr '\n' ' ')"
fi
for f in target/surefire-reports/*.txt target/failsafe-reports/*.txt; do
  [ -f "$f" ] || continue
  if grep -q "FAILURE\|ERROR" "$f"; then
    echo "::error file=$f::$(head -c 1500 "$f" | tr '\n' ' | ')"
  fi
done
