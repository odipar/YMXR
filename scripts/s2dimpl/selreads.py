"""selreads.py tune frames: the routines of the buffered map core that read
an effect's FX_SELECT during the advance, with the count of each."""
import sys, os, bisect, collections
sys.path.insert(0, os.path.dirname(__file__))
os.environ['MAP'] = '1'
from common import *
from unicorn import *
from unicorn.m68k_const import *
defs = [t.MAP_ON]
plain, buffered = t.build(defs), t.build(defs + [t.BUF_ON])
pair = t.buffered_pair(sys.argv[1], WORK, plain, buffered, t.BUFFERED_AHEAD)
tune, one, other = pair
sym = buffered[1]
rev = sorted((v, k) for k, v in sym.items() if k in sym.text and not k.startswith('.'))
keys = [v for v, _ in rev]
def name(pc):
    i = bisect.bisect_right(keys, pc - t.CODE) - 1
    return rev[i][1]
fx = t.BUFFERED_WS + t.equate("WS_FX", sym)
size, sel = t.equate("FX_SIZE", sym), t.equate("FX_SELECT", sym)
seen = collections.Counter()
for e in range(4):
    at = fx + e * size + sel
    def rd(mu, access, address, sz, value, data, e=e):
        seen[(name(mu.reg_read(UC_M68K_REG_PC)), e)] += 1
    other.mu.hook_add(UC_HOOK_MEM_READ, rd, begin=at, end=at)
for f in range(int(sys.argv[2])):
    other.call("advance", a0=t.BUFFERED_WS)
    other.call("play", a0=t.BUFFERED_WS)
for k, v in sorted(seen.items()):
    print(k, v)
