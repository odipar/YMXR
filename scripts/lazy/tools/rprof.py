"""Cycles by routine, frame by frame: rprof.py frames tune (ABS=1, MAP=1,
TREE, WORK, TOP, F). Each instruction's cycles go to the global label at
or before it (flat), outside the core to 'out'. For the plain call, the
advance and the buffered play call: per routine the cycles over the
frames, then the margins of decision 2 and the TOP frames of most cost
over the plain call with their routines."""
import sys, os, bisect, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import *
t.PCREL = os.environ.get('ABS') != '1'
frames = int(sys.argv[1])
t.MOST_FRAMES = frames
sys.path.insert(0, os.path.join(t.DTX_REPO, '68k', 'test', 'emu'))
import test_dtx
t.with_movep(test_dtx)
defs = ['-dYMXR_PCREL=0'] if not t.PCREL else []
if os.environ.get('MAP') == '1':
    defs.append(t.MAP_ON)
t.DEFINES[:] = defs
plain, buffered = t.build(defs), t.build(defs + [t.BUF_ON])


def table(built):
    code, sym = built
    seen = {}
    for n, v in sym.items():
        if n in sym.text and '.' not in n and 0 <= v < len(code):
            if v not in seen or (seen[v].startswith('ymxr_') is False and n.startswith('ymxr_')):
                seen[v] = n
    at = sorted(seen.items())
    return [t.CODE + a for a, _ in at], [n for _, n in at], t.CODE + len(code)


class Prof:
    def __init__(self, m, built):
        self.addr, self.names, self.end = table(built)
        self.spent = collections.Counter()
        c = t.CyclesOn(test_dtx)
        c.attach(m)
        self.c = c
        counter = c.counter
        inner = counter._settle
        addr, names, end, spent = self.addr, self.names, self.end, self.spent

        def settle(next_pc):
            pending = counter.pending
            before = counter.cycles
            inner(next_pc)
            if pending is None:
                return
            pc = pending[0]
            if t.CODE <= pc < end:
                k = bisect.bisect_right(addr, pc) - 1
                spent[names[k] if k >= 0 else 'head'] += counter.cycles - before
            else:
                spent['out'] += counter.cycles - before
        counter._settle = settle

    def call(self, m, name):
        self.c._settle(None)
        was = collections.Counter(self.spent)
        b = self.c.cycles
        d0 = m.call(name, a0=t.BUFFERED_WS)
        self.c._settle(None)
        d = collections.Counter(self.spent)
        d.subtract(was)
        return d0, self.c.cycles - b, +d


_, one, other = t.buffered_pair(sys.argv[2], WORK, plain, buffered, 1)
pp, pb = Prof(one, (one.code, one.symbols)), Prof(other, (other.code, other.symbols))
# HITS, a regular expression over global labels: the entries of each of
# their labels, local ones included, out of the listing
hits = collections.Counter()
if os.environ.get('HITS'):
    import re, subprocess
    lst = os.path.join(WORK, 'hits.lst')
    r = subprocess.run(['rmac', '-m68000', '-fr', '-l*' + lst, '-i' + TREE + '/68k'] + defs +
                       [t.BUF_ON, '-o', lst + '.bin', TREE + '/68k/YMXR.S'], capture_output=True)
    assert r.returncode == 0
    want = re.compile(os.environ['HITS'])
    glob, labs = '', {}
    for line in open(lst, errors='replace'):
        m = re.match(r'^\s*(\d+\s+)?([0-9A-F]{8})\s+([0-9A-Fx]+)\s+[@\-]?\s?(.*)$', line)
        if not m:
            continue
        lm = re.match(r'^\s*([A-Za-z_.][\w.~]*):', m.group(4))
        if lm:
            n = lm.group(1)
            if not n.startswith('.'):
                glob = n
            if want.match(glob):
                labs[t.CODE + int(m.group(2), 16)] = n if not n.startswith('.') else glob + n
    hook_counter = pb.c.counter
    inner2 = hook_counter._settle
    def settle2(next_pc):
        pending = hook_counter.pending
        inner2(next_pc)
        if pending is not None and pending[0] in labs:
            hits[labs[pending[0]]] += 1
    hook_counter._settle = settle2
rows = []
tot = {'plain': collections.Counter(), 'adv': collections.Counter(), 'play': collections.Counter()}
for f in range(frames):
    _, a, ra = pb.call(other, 'advance')
    d0, p, rp = pp.call(one, 'play')
    _, b, rb = pb.call(other, 'play')
    if d0 == 0xFFFFFFFF:
        break
    tot['plain'].update(rp)
    tot['adv'].update(ra)
    tot['play'].update(rb)
    rows.append((f, p, a, b, rp, ra, rb))
n = len(rows)
F = int(os.environ.get('F', '398'))
P = [r[1] for r in rows]
B = [r[2] + r[3] for r in rows]
avg = lambda x: sum(x) / float(len(x))
aa, am = F + 0.25 * avg(P), F + 0.4 * max(P)
print('%s: frames %d plain avg %.0f most %d; both avg %.0f most %d; over avg %.0f (allowed %.0f,'
      ' margin %.0f) most %d (allowed %.0f, margin %.0f)' % (
          os.path.basename(sys.argv[2]), n, avg(P), max(P), avg(B), max(B), avg(B) - avg(P), aa,
          aa - (avg(B) - avg(P)), max(B) - max(P), am, am - (max(B) - max(P))))
for k in ('plain', 'adv', 'play'):
    print('  %s by routine, per frame:' % k, ' '.join(
        '%s=%.0f' % (r, v / float(n)) for r, v in tot[k].most_common(int(os.environ.get('NR', '14')))))
if hits:
    print('  hits:', ' '.join('%s=%d' % (k.replace('ymxr_', ''), v) for k, v in sorted(hits.items())))
for r in sorted(rows, key=lambda r: -(r[2] + r[3]))[:int(os.environ.get('TOP', '3'))]:
    print('  frame %d plain %d adv %d play %d both %d' % (r[0], r[1], r[2], r[3], r[2] + r[3]))
    if os.environ.get('DIFF'):
        d = collections.Counter(r[5])
        d.update(r[6])
        d.subtract(r[4])
        print('    both less plain:', ' '.join('%s=%d' % x for x in sorted(
            d.items(), key=lambda x: -abs(x[1])) if x[1])[:3000])
        continue
    for k, d in (('plain', r[4]), ('adv', r[5]), ('play', r[6])):
        print('    %s:' % k, ' '.join('%s=%d' % x for x in d.most_common(16)))
