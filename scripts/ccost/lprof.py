"""Cycles by instruction in one frame: lprof.py frames tune frame (ABS=1,
MAP=1, TREE, WORK, TOP). Plays the tune to the frame, then lists the
frame's instructions of the plain call and of the buffered advance and
play call, by cycles, with the listing's line; the ring's code as 'ring'."""
import sys, re, subprocess, collections
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/ccost/tools')
from common import *
t.PCREL = os.environ.get('ABS') != '1'
frames = int(sys.argv[1])
t.MOST_FRAMES = frames
want = int(sys.argv[3])
sys.path.insert(0, os.path.join(t.DTX_REPO, '68k', 'test', 'emu'))
import test_dtx
t.with_movep(test_dtx)
defs = ['-dYMXR_PCREL=0'] if not t.PCREL else []
if os.environ.get('MAP') == '1':
    defs.append(t.MAP_ON)
plain, buffered = t.build(defs), t.build(defs + [t.BUF_ON])


def listing(extra):
    lst = os.path.join(WORK, 'l%d.lst' % len(extra))
    r = subprocess.run(['rmac', '-m68000', '-fr', '-l*' + lst, '-i' + TREE + '/68k'] + defs + extra +
                       ['-o', lst + '.bin', TREE + '/68k/YMXR.S'], capture_output=True)
    assert r.returncode == 0
    out, glob = {}, ''
    for line in open(lst, errors='replace'):
        m = re.match(r'^\s*(\d+\s+)?([0-9A-F]{8})\s+([0-9A-Fx]+)\s+[@\-]?\s?(.*)$', line)
        if not m:
            continue
        src = m.group(4).rstrip()
        lm = re.match(r'^\s*([A-Za-z_][\w]*):', src)
        if lm:
            glob = lm.group(1)
        a = t.CODE + int(m.group(2), 16)
        if a not in out and src.split(';')[0].strip() and not src.lstrip().startswith('.'):
            out[a] = '%-18s %s' % (glob[:18], re.sub(r'\s+', ' ', src.split(';')[0].strip()))
    return out


class Lines:
    def __init__(self, m):
        c = t.CyclesOn(test_dtx)
        c.attach(m)
        self.c, self.on = c, False
        self.spent = collections.Counter()
        counter = c.counter
        inner = counter._settle

        def settle(next_pc):
            pending = counter.pending
            before = counter.cycles
            inner(next_pc)
            if pending is not None and self.on:
                self.spent[pending[0]] += counter.cycles - before
        counter._settle = settle

    def call(self, m, name, on):
        self.on = on
        self.c._settle(None)
        d0 = m.call(name, a0=t.BUFFERED_WS)
        self.c._settle(None)
        self.on = False
        return d0


_, one, other = t.buffered_pair(sys.argv[2], WORK, plain, buffered, 1)
lp, lb = Lines(one), Lines(other)
for f in range(want + 1):
    lb.call(other, 'advance', f == want)
    adv = dict(lb.spent)
    lp.call(one, 'play', f == want)
    lb.call(other, 'play', f == want)
names = {'plain': listing([]), 'buffered': listing([t.BUF_ON])}
top = int(os.environ.get('TOP', '60'))
for title, sp, nm in (('plain', lp.spent, names['plain']), ('buffered', lb.spent, names['buffered'])):
    code = [(a, c) for a, c in sp.items() if a in nm]
    other_ = sum(c for a, c in sp.items() if a not in nm)
    print('== %s frame %d: %d cycles, %d outside the core' % (title, want, sum(sp.values()), other_))
    for a, c in sorted(code, key=lambda x: -x[1])[:top]:
        print('%6d %06X %s' % (c, a, nm[a]))
