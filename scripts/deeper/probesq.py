"""Hits of the square writers and emitters: usage probesq.py frames tune...
(ABS=1, MAP=1), TREE the tree."""
import sys, collections
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/deeper/tools')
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
plain, buffered = t.build(defs), t.build(defs + [t.BUF_ON])
sym = buffered[1]
names = [n for n in ('ymxr_psh', 'ymxr_ps', 'ymxr_ps0', 'ymxr_esquare', 'ymxr_elsquare') if n in sym]
want = {t.CODE + sym[n]: n for n in names}
for path in sys.argv[2:]:
    pair = t.buffered_pair(path, WORK, plain, buffered, 1)
    if isinstance(pair, str):
        print(os.path.basename(path)[:40], pair)
        continue
    _, one, other = pair
    c = t.CyclesOn(test_dtx)
    c.attach(other)
    counter = c.counter
    inner = counter._settle
    hits = collections.Counter()
    def settle(next_pc):
        pending = counter.pending
        inner(next_pc)
        if pending is not None and pending[0] in want:
            hits[want[pending[0]]] += 1
    counter._settle = settle
    for f in range(frames):
        other.call('advance', a0=t.BUFFERED_WS)
        if other.call('play', a0=t.BUFFERED_WS) == 0xFFFFFFFF:
            break
    print(os.path.basename(path)[:40], ' '.join('%s=%d' % (n[5:], hits[n]) for n in names))
