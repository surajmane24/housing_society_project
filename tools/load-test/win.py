"""win.py <label>   the figures and marks P1 to P6 of a run. Run it in the folder of the results (LOAD_OUT)."""
import re
import statistics
import sys

MB = 1048576
label = sys.argv[1]
load = open(label + '.load').read()
state = open(label + '.state').read()
limit = int(open(label + '.limit').read().split()[1])
start = int(re.search(r'START (\d+)', load).group(1))
end = re.search(r'END (\d+)', load)
end = int(end.group(1)) - 8 if end else 10**12

rows = []  # second, anon, peak, oom_kill, threads
for line in open(label + '.mem'):
    p = line.split()
    if len(p) > 14 and start <= int(p[0]) <= end:
        rows.append((int(p[0]) - start, int(p[2]) / MB, int(p[8]) / MB, int(p[10]), int(p[14])))
seconds = rows[-1][0]
highest = max(r[1] for r in rows)
gap = max((b[0] - a[0] for a, b in zip(rows, rows[1:])), default=0)
print('%d s, %d samples (longest gap %d s), highest anon %.1f, peak %.0f, limit %d, threads at most %d'
      % (seconds, len(rows), gap, highest, max(r[2] for r in rows), limit, max(r[4] for r in rows)))


def median(first, last):
    """The median of anon between two minutes; None when the run was shorter."""
    w = [r[1] for r in rows if first * 60 <= r[0] < last * 60]
    return statistics.median(w) if w and seconds >= last * 60 - 10 else None


accepted = {n: int(c) for n, c in re.findall(r'accepted at (\w+): (\d+)', load)}
progress = []  # second and accepted pictures per address up to then, from the lines the load writes every 30 seconds
for line in re.findall(r'^(\d+)s \{(.*)\}', load, re.M):
    progress.append((int(line[0]), {n: sum(int(c) for c in re.findall(r'_%s 201=(\d+)' % n, line[1])) for n in accepted}))


def accepted_in(first, last):
    """Accepted pictures per address between two minutes (to the nearest line of the load)."""
    def until(minute):
        return max((p for p in progress if p[0] <= minute * 60 + 15), default=(0, dict.fromkeys(accepted, 0)))[1]
    return {n: until(last)[n] - until(first)[n] for n in accepted}


everywhere = True  # pictures accepted at every address in every full window
for m in range(0, seconds // 60 + 1, 10):
    w = [r for r in rows if m * 60 <= r[0] < (m + 10) * 60]
    if w:
        v = [r[1] for r in w]
        got = accepted_in(m, m + 10)
        everywhere = everywhere and (all(got.values()) or seconds < (m + 10) * 60 - 10)
        print('min %d-%d  n=%d  median %.1f  highest %.1f  threads %d  accepted %s'
              % (m, m + 10, len(v), statistics.median(v), max(v), max(r[4] for r in w), got))

errors = re.search(r'answers 500: (\d+)', load)
share = re.search(r'of them 429: .*', load)
print('accepted', accepted, '| answers 500:', errors.group(1) if errors else 'unknown', '|', share.group(0) if share else '429 unknown')
for line in re.findall(r'^uploads by answer: .*', load, re.M):
    print(line)
try:
    for line in open(label + '.direct'):  # bytes of Java's direct memory
        print('direct memory,', line.split()[0] + ':', re.search(r'POOL direct used=\d+', line).group(0))
except (OSError, AttributeError):
    print('direct memory unknown')


def mark(name, ok, text):
    print(name, 'not measured' if ok is None else 'PASS' if ok else 'MISSED', '-', text)


def growth(a, b, most):
    if a is None or b is None:
        return None, 'the run was too short'
    return b - a <= most, '%+.1f MB, at most +%d' % (b - a, most)


mark('P1', rows[-1][3] == 0 and 'restarts=0 oomkilled=false' in state, 'oom_kill 0, not restarted')
mark('P2', errors is not None and errors.group(1) == '0' and 'OutOfMemoryError in the log: 0' in state, 'no answer 500, no OutOfMemoryError in the log')
mark('P3', highest <= 0.9 * limit, 'highest anon %.1f of at most %.0f' % (highest, 0.9 * limit))
mark('P4', *growth(median(20, 30), median(50, 60), 15))
mark('P5', seconds >= 7190 and sum(accepted.values()) >= 2000 and all(accepted.values()) and everywhere,
     '%d s and %d pictures; needed 120 minutes and 2,000, some at every address in every 10 minutes' % (seconds, sum(accepted.values())))
mark('P6', *growth(median(50, 60), median(110, 120), 20))
