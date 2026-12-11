"""Cycles by label, local labels included, for the frames of most cost:
lprof.py frames tune (MAP, ABS, TOP, N; TREE, WORK). Each instruction's
cycles go to the label at or before it in the rmac listing of the core the
tune runs, on the plain and on the buffered core."""
import sys, os, bisect, collections, re, subprocess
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
r = t.buffered_pair(sys.argv[2], WORK, plain, buffered, 1)
_, one, other = r


def labels(m):
    """The labels of the core machine m runs, out of a listing of the same
    defines, checked against its bytes."""
    dd = sorted(set(m.defines)) if hasattr(m, 'defines') else None
    return None


def listing(dset):
    lst = os.path.join(WORK, 'l%d.lst' % abs(hash(tuple(dset))))
    rr = subprocess.run(['rmac', '-m68000', '-fr', '-l*' + lst, '-i' + TREE + '/68k'] + list(dset) +
                        ['-o', lst + '.bin', TREE + '/68k/YMXR.S'], capture_output=True)
    assert rr.returncode == 0, rr.stdout + rr.stderr
    glob, at = '', {}
    for line in open(lst, errors='replace'):
        mm = re.match(r'^\s*(\d+\s+)?([0-9A-F]{8})\s+([0-9A-Fx]+)\s+[@\-]?\s?(.*)$', line)
        if not mm:
            continue
        lm = re.match(r'^\s*([A-Za-z_.][\w.~]*):', mm.group(4))
        if lm:
            n = lm.group(1)
            if not n.startswith('.'):
                glob = n
                at.setdefault(t.CODE + int(mm.group(2), 16), n)
            else:
                at.setdefault(t.CODE + int(mm.group(2), 16), glob + n)
    return open(lst + '.bin', 'rb').read(), sorted(at.items())


def defset(m, base):
    extra = ['-dYMXR_DEFER=1'] if 'ymxr_take' in m.symbols else []
    b, at = listing(base + extra)
    assert len(b) == len(m.code) if hasattr(m, 'code') else True
    return at


class Prof:
    def __init__(self, m, at):
        self.addr = [a for a, _ in at]
        self.names = [n for _, n in at]
        self.spent = collections.Counter()
        c = t.CyclesOn(test_dtx)
        c.attach(m)
        self.c = c
        counter = c.counter
        inner = counter._settle
        addr, names, spent = self.addr, self.names, self.spent

        def settle(next_pc):
            pending = counter.pending
            before = counter.cycles
            inner(next_pc)
            if pending is None:
                return
            pc = pending[0]
            k = bisect.bisect_right(addr, pc) - 1
            spent[names[k] if k >= 0 and pc < t.CODE + 0x10000 else 'out'] += counter.cycles - before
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


pp = Prof(one, defset(one, defs))
pb = Prof(other, defset(other, defs + [t.BUF_ON]))
from unicorn import UC_HOOK_CODE
hits = collections.Counter()
for name in [x for x in os.environ.get('HITS', '').split(',') if x]:
    if name in other.symbols:
        at = t.CODE + other.symbols[name]
        other.mu.hook_add(UC_HOOK_CODE, lambda mu, a, sz, n: hits.update([n]), user_data=name,
                          begin=at, end=at)
rows = []
for f in range(frames):
    hits.clear()
    _, a, ra = pb.call(other, 'advance')
    d0, p, rp = pp.call(one, 'play')
    _, b, rb = pb.call(other, 'play')
    if d0 == 0xFFFFFFFF:
        break
    rows.append((f, p, a, b, rp, ra, rb, dict(hits)))
N = int(os.environ.get('N', '30'))
for r in sorted(rows, key=lambda r: -(r[2] + r[3] - r[1]))[:int(os.environ.get('TOP', '2'))]:
    print('frame %d plain %d adv %d play %d over %d hits %s' % (r[0], r[1], r[2], r[3], r[2] + r[3] - r[1], r[7]))
    for k, d in (('plain', r[4]), ('adv', r[5]), ('play', r[6])):
        print('  %s:' % k, ' '.join('%s=%d' % x for x in d.most_common(N)))
