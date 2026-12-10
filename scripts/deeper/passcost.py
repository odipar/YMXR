"""The cycles of each pass of following by its kind: usage passcost.py
frames tune (ABS=1), TREE the tree: a mark pass (a start in the frame
before), an event pass that finds a halt, and one that finds only a source
another start replaced."""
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
plain, buffered = t.build(defs), t.build(defs + [t.BUF_ON])
sym = buffered[1]
lo, hi = t.CODE + sym['ymxr_mfol'], t.CODE + sym['ymxr_mcols']
mark, halt, off = [t.CODE + sym['ymxr_mfol'] + d for d in (0x472 - 0x44c, 0x548 - 0x44c, 0x54c - 0x44c)]
_, one, other = t.buffered_pair(sys.argv[2], WORK, plain, buffered, 1)
c = t.CyclesOn(test_dtx)
c.attach(other)
counter = c.counter
inner = counter._settle
st = {'cyc': 0, 'hits': collections.Counter()}
def settle(next_pc):
    pending = counter.pending
    before = counter.cycles
    inner(next_pc)
    if pending is not None and lo <= pending[0] < hi:
        st['cyc'] += counter.cycles - before
        st['hits'][pending[0]] += 1
counter._settle = settle
kinds = collections.defaultdict(list)
for f in range(frames):
    st['cyc'] = 0; st['hits'].clear()
    other.call('advance', a0=t.BUFFERED_WS)
    if other.call('play', a0=t.BUFFERED_WS) == 0xFFFFFFFF:
        break
    if st['cyc'] == 0:
        continue
    h = st['hits']
    k = 'mark' if h[mark] else ('halt' if h[halt] else ('replaced' if h[off] else 'other'))
    kinds[k].append(st['cyc'])
for k, v in sorted(kinds.items()):
    print(k, len(v), 'average %.0f, least %d, most %d' % (sum(v) / len(v), min(v), max(v)))
