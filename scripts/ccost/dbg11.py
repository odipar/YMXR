import sys, os, struct
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/ccost/tools')
from common import *
t.PCREL = os.environ.get('ABS') != '1'
sys.path.insert(0, os.path.join(t.DTX_REPO, '68k', 'test', 'emu'))
import test_dtx
t.with_movep(test_dtx)
defs = ['-dYMXR_PCREL=0'] if not t.PCREL else []
defs.append(t.MAP_ON)
plain, buffered = t.build(defs), t.build(defs + [t.BUF_ON])
_, one, other = t.buffered_pair(sys.argv[1], WORK, plain, buffered, 1)
sym = buffered[1]
fx = int(sys.argv[3])
cnt = t.CODE + sym['ymxr_cnt%d' % fx]
def w(m, a, n=2):
    return m.mu.mem_read(a, n).hex()
names = ['TICKC_SEL', 'TICKC_PTR', 'TICKC_LASTP', 'TICKC_CELL', 'TICKC_CNTA']
off = {n: sym[n] for n in names if n in sym}
print('offsets', off)
for f in range(int(sys.argv[2]) + 1):
    other.call('advance', a0=t.BUFFERED_WS)
    one.call('play', a0=t.BUFFERED_WS)
    other.call('play', a0=t.BUFFERED_WS)
    vec = [w(other, v, 4) for v in (0x134, 0x120, 0x114, 0x110)]
    print(f, 'sel', w(other, cnt + off['TICKC_SEL'], 1), 'ptr', w(other, cnt + off['TICKC_PTR'], 2 if t.PCREL else 4),
          'lastp', w(other, cnt + off['TICKC_LASTP']), 'loopw', w(other, cnt + off['TICKC_CELL'] - 2), 'cell', w(other, cnt + off['TICKC_CELL'], 2 if t.PCREL else 4),
          'cnt', hex(cnt), 'vec', vec)
