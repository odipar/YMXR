import os, sys
from common import t, WORK
t.MAP = os.environ.get('MAP') == '1'
if t.MAP:
    t.DEFINES[:] = [t.MAP_ON]
t.MOST_FRAMES = int(os.environ.get('F', '60'))
plain, buffered = t.buffered_builds()
sym = buffered[1]
path = sys.argv[1]
pair = t.buffered_pair(path, WORK, plain, buffered, t.BUFFERED_AHEAD)
print(t.schedule_said(path, buffered))
tune, one, other = pair
names = sorted((v, k) for k, v in sym.items() if not k.startswith('.'))
def name(off):
    best = max((v, k) for v, k in names if v <= off)
    return '%s+%d' % (best[1], off - best[0])
for k in ('WS_FX', 'FX_SIZE', 'FX_TRK'):
    pass
for e in range(4):
    print('FX_TRK', e, other.byte(t.BUFFERED_WS + t.equate('WS_FX', sym) + e * t.equate('FX_SIZE', sym) + t.equate('FX_TRK', sym)))
print('bhead', bytes(other.mu.mem_read(t.CODE + sym['ymxr_bhead'], 4)).hex(), 'bschrd', bytes(other.mu.mem_read(t.CODE + sym['ymxr_bschrd'], 4)).hex())
try:
    for i in range(8):
        print(other.call('advance', a0=t.BUFFERED_WS))
except AssertionError as bad:
    pc = int(str(bad).split('pc ')[-1], 16)
    print(bad, name(pc - t.CODE))
