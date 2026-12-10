"""Per-instruction cycles of the model's pass on chosen frames: usage
prof5.py frames tune listing frame... (ABS=1, MAP=1). Prints, for each
frame named, the advance's cycles in ymxr_model..ymxr_mcols and in the
head, by instruction, with the listing's text."""
import sys, re
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/deeper/tools')
from common import *
t.PCREL = os.environ.get('ABS') != '1'
t.MOST_FRAMES = int(sys.argv[1])
t.SCHEDULE_ALL = os.environ.get('ALL') == '1'
sys.path.insert(0, os.path.join(t.DTX_REPO, '68k', 'test', 'emu'))
import test_dtx
t.with_movep(test_dtx)
defs = ['-dYMXR_PCREL=0'] if not t.PCREL else []
if os.environ.get('MAP') == '1':
    defs.append(t.MAP_ON)
plain, buffered = t.build(defs), t.build(defs + [t.BUF_ON])
sym = buffered[1]
text = {}
for line in open(sys.argv[3]):
    m = re.match(r'\s*\d+\s+([0-9A-F]{8})\s+[0-9A-Fx]+\s+(.*)$', line)
    if m:
        text.setdefault(int(m.group(1), 16), m.group(2).rstrip()[:90])
lo, hi = min(sym['ymxr_model'], sym.get('ymxr_mfol', 1 << 30)), sym[os.environ.get('END', 'ymxr_mcols')]
pair = t.buffered_pair(sys.argv[2], WORK, plain, buffered, 1)
_, one, other = pair
c = t.CyclesOn(test_dtx)
c.attach(other)
counter = c.counter
inner = counter._settle
per = {}
def settle(next_pc):
    pending = counter.pending
    before = counter.cycles
    inner(next_pc)
    if pending is not None:
        per[pending[0]] = per.get(pending[0], 0) + counter.cycles - before
counter._settle = settle
want = set(int(x) for x in sys.argv[4:])
for f in range(int(sys.argv[1])):
    per.clear()
    c._settle(None)
    other.call('advance', a0=t.BUFFERED_WS)
    c._settle(None)
    other.call('play', a0=t.BUFFERED_WS)
    if f in want:
        tot = 0
        print('== frame', f)
        for a in sorted(per):
            off = a - t.CODE
            if lo <= off < hi or sym['ymxr_bhead'] <= off < sym['ymxr_bhead'] + 4 or sym['ymxr_bmodel'] <= off < sym['ymxr_bmodel'] + 6 or sym['ymxr_bhead'] + 4 <= off < sym['ymxr_bhead'] + 6:
                print('%6x %4d %s' % (off, per[a], text.get(off, '?')))
                tot += per[a]
        print('total', tot)
