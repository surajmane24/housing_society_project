"""docker exec <project>-be cat /proc/1/smaps | python smaps.py   what the memory of the server is made of
python smaps.py <label>.smaps/*   the areas of several moments side by side, in MB: what grows during a run"""
import re
import sys
from collections import defaultdict


def areas(lines):
    """Every area of the process: start, end, rights, name, kB in memory."""
    rows = []
    for line in lines:
        m = re.match(r'([0-9a-f]+)-([0-9a-f]+) (\S+) \S+ \S+ \S+\s*(.*)', line)
        if m:
            rows.append([int(m[1], 16), int(m[2], 16), m[3], m[4].strip(), 0])
        elif line.startswith('Rss:'):
            rows[-1][4] = int(line.split()[1])
    return rows


def kind(a, b, name):
    size = (b - a) / 1048576
    if name.startswith('['):
        return name
    if name:
        return 'file/jar/so'
    if a >= 0xe0000000 and b <= 0x101000000:
        return 'java heap'
    if a % (64 * 1048576) == 0 and size <= 64:
        return 'arena-start(64MB aligned)'
    if size <= 1.1:
        return '<=1MB (thread stacks etc)'
    return '1-8MB' if size < 8 else '8-64MB' if size <= 64 else '>64MB'


def by_kind(rows):
    g = defaultdict(lambda: [0, 0])
    for a, b, _, name, rss in rows:
        g[kind(a, b, name)][0] += 1
        g[kind(a, b, name)][1] += rss
    return g


if len(sys.argv) > 1:
    moments = [by_kind(areas(open(f))) for f in sys.argv[1:]]
    kinds = sorted({k for g in moments for k in g}, key=lambda k: -moments[-1][k][1])
    for k in kinds:
        print('%-28s' % k, ' '.join('%5.0f' % (g[k][1] / 1024) for g in moments))
    print('%-28s' % 'all', ' '.join('%5.0f' % (sum(v[1] for v in g.values()) / 1024) for g in moments))
else:
    rows = areas(sys.stdin)
    for k, v in sorted(by_kind(rows).items(), key=lambda x: -x[1][1]):
        print('%-28s n=%4d rss=%6.0f MB' % (k, v[0], v[1] / 1024))
    print('big:', [(hex(a), round((b - a) / 1048576), p, round(r / 1024)) for a, b, p, n, r in sorted(rows, key=lambda x: -x[4])[:14]])
