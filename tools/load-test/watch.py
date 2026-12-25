"""watch.py <label>   next to a long run, in the folder of the results: ends it (file STOP) when it cannot pass any more."""
import re
import statistics
import sys
import time
from pathlib import Path

MB = 1048576
label = sys.argv[1]
limit = int(Path(label + '.limit').read_text().split()[1])


def rows():
    start = int(re.search(r'START (\d+)', Path(label + '.load').read_text()).group(1))
    parts = (line.split() for line in open(label + '.mem'))
    return [(int(p[0]) - start, int(p[2]) / MB) for p in parts if len(p) > 12 and int(p[0]) >= start]


def median(r, first, last):
    return statistics.median([x[1] for x in r if first * 60 <= x[0] < last * 60])


def stop(why):
    print(time.strftime('%H:%M:%S'), why, flush=True)
    Path('STOP').touch()
    raise SystemExit


while True:
    time.sleep(10)
    try:
        r = rows()
    except (OSError, AttributeError):
        continue
    if not r:
        continue
    if ' END ' in ' ' + Path(label + '.load').read_text().replace('\n', ' '):
        raise SystemExit
    if time.time() - Path(label + '.mem').stat().st_mtime > 90:
        stop('no samples any more')
    if any(b[0] - a[0] > 60 for a, b in zip(r, r[1:])):
        stop('BROKEN: a gap in the samples (did the computer sleep?), the run does not count')
    if r[-1][1] > 0.9 * limit:
        stop('P3 missed: %.1f' % r[-1][1])
    if r[-1][0] > 3605 and median(r, 50, 60) - median(r, 20, 30) > 15:
        stop('P4 missed: %+.1f' % (median(r, 50, 60) - median(r, 20, 30)))
