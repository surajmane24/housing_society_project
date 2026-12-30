"""win.py <label>   the figures and the marks P1, P2, P3, P5, G1 and G2 of a run (F-009 AC-17.2). Run it in the folder of the results (LOAD_OUT).

The marks were fixed before the run that they judge. Do not change one to make a run pass."""
import math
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

rows = []  # second since START, anon, peak, oom_kill, threads; every sample under load
highest = 0  # of the whole run: also of the seconds in which the last answers come in
for line in open(label + '.mem'):
    p = line.split()
    if len(p) > 14 and start <= int(p[0]):
        highest = max(highest, int(p[2]) / MB)
    if len(p) > 14 and start <= int(p[0]) <= end:
        rows.append((int(p[0]) - start, int(p[2]) / MB, int(p[8]) / MB, int(p[10]), int(p[14])))
seconds = rows[-1][0]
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
for line in re.findall(r'^(?:export |exports by answer|all \d+ export threads).*', load, re.M):  # with LOAD_EXPORTS; a 500 of an export counts in P2
    print(line)
try:
    for line in open(label + '.direct'):  # bytes of Java's direct memory
        print('direct memory,', line.split()[0] + ':', re.search(r'POOL direct used=\d+', line).group(0))
except (OSError, AttributeError):
    print('direct memory unknown')


def trend(first, last):
    """The straight line (least squares) through all samples between two minutes, in MB an hour, with its standard error: (a) the ordinary one, (b) the
    one from blocks of 3 minutes, which also holds when neighbouring samples are alike. None when the run was shorter."""
    w = [r for r in rows if first * 60 <= r[0] < last * 60]
    if seconds < last * 60 - 10 or len(w) < 3:
        return None
    x = [r[0] / 3600 for r in w]
    m, mean = sum(x) / len(x), sum(r[1] for r in w) / len(w)
    sx = sum((v - m) ** 2 for v in x)
    slope = sum((v - m) * (r[1] - mean) for v, r in zip(x, w)) / sx
    residuals = [r[1] - mean - slope * (v - m) for v, r in zip(x, w)]
    blocks = {}
    for v, r, rest in zip(x, w, residuals):
        blocks[r[0] // 180] = blocks.get(r[0] // 180, 0) + (v - m) * rest  # whole part of x * 20
    k = len(blocks)
    return (slope, math.sqrt(sum(r * r for r in residuals) / (len(w) - 2) / sx), math.sqrt(sum(b * b for b in blocks.values()) * k / (k - 2)) / sx)


def low(first, last):
    """The 5 % value of anon between two minutes: the lowest memory, without the pictures in work at that second."""
    w = sorted(r[1] for r in rows if first * 60 <= r[0] < last * 60)
    return w[int(0.05 * (len(w) - 1))] if w and seconds >= last * 60 - 10 else None


def mark(name, ok, text):
    print(name, 'not measured' if ok is None else 'PASS' if ok else 'MISSED', '-', text)


def information(name, a, b, most):
    text = 'the run was too short' if a is None or b is None else '%+.1f MB (was: at most +%d)' % (b - a, most)
    print(name, 'for information, not a mark -', text)


mark('P1', rows[-1][3] == 0 and 'restarts=0 oomkilled=false' in state, 'oom_kill 0, not restarted')
mark('P2', errors is not None and errors.group(1) == '0' and 'OutOfMemoryError in the log: 0' in state, 'no answer 500, no OutOfMemoryError in the log')
mark('P3', highest <= 0.9 * limit, 'highest anon %.1f of at most %.1f' % (highest, 0.9 * limit))
mark('P5', seconds >= 7190 and sum(accepted.values()) >= 2000 and all(accepted.values()) and everywhere,
     '%d s and %d pictures; needed 120 minutes and 2,000, some at every address in every 10 minutes' % (seconds, sum(accepted.values())))
line = trend(20, 120)
if line:
    slope, ordinary, by_blocks = line
    error = max(ordinary, by_blocks)
    mark('G1', slope + 2 * error <= 20, 'slope %+.1f MB an hour, standard error %.1f (ordinary %.1f, by blocks %.1f): slope + 2 x error %+.1f, at most +20.0'
         % (slope, error, ordinary, by_blocks, slope + 2 * error))
else:
    mark('G1', None, 'the run was too short')
early, late = low(20, 50), low(90, 120)
if early is not None and late is not None:
    mark('G2', late - early <= 15, '5 %% value of minutes 20-50 %.1f, of minutes 90-120 %.1f: %+.1f MB, at most +15.0' % (early, late, late - early))
else:
    mark('G2', None, 'the run was too short')
information('P4', median(20, 30), median(50, 60), 15)
information('P6', median(50, 60), median(110, 120), 20)
