"""dbg.py tune [frames]: advances of the buffered map core on a tune, with
the program counter of the last instructions before a write outside memory."""
import sys, os, collections
sys.path.insert(0, os.path.dirname(__file__))
os.environ['MAP'] = '1'
from common import *
from unicorn import *
from unicorn.m68k_const import *
path = sys.argv[1]
t.PCREL = os.environ.get('ABS') != '1'
t.PERF = os.environ.get('PERF') == '1'
defs = ([] if t.PCREL else ['-dYMXR_PCREL=0']) + (['-dYMXR_PERF=1'] if t.PERF else []) + [t.MAP_ON]
plain, buffered = t.build(defs), t.build(defs + [t.BUF_ON])
pair = t.buffered_pair(path, WORK, plain, buffered, t.BUFFERED_AHEAD)
assert not isinstance(pair, str), pair
tune, one, other = pair
syms = buffered[1]
rev = sorted((v, k) for k, v in syms.items() if isinstance(v, int) and k.startswith(('ymxr_', 'YMXR_'))
             and k not in ('ymxr_reach',) and 0 < v < len(buffered[0]))
import bisect
def name(pc):
    off = pc - t.CODE
    i = bisect.bisect_right([v for v, _ in rev], off) - 1
    return "%s+%d" % (rev[i][1], off - rev[i][0]) if i >= 0 else hex(pc)
last = collections.deque(maxlen=400)
became = []
def code(mu, addr, size, data):
    a2 = mu.reg_read(UC_M68K_REG_A2)
    if last and a2 == 0xFFFF8800 and last[-1][1] != a2 and not became:
        became.append(list(last))
    last.append((addr, a2, mu.reg_read(UC_M68K_REG_A3)))
other.mu.hook_add(UC_HOOK_CODE, code)
hit = []
def stray(mu, access, address, size, value, data):
    if not hit:
        hit.append(list(last))
other.mu.hook_add(UC_HOOK_MEM_WRITE, stray, begin=0xFFFF8000, end=0xFFFF8FFF)
for f in range(int(sys.argv[2]) if len(sys.argv) > 2 else 8):
    try:
        other.call("advance", a0=t.BUFFERED_WS)
    except AssertionError as e:
        print("advance", f, e)
        for a, a2, a3 in (became[0] if became else hit[0] if hit else last):
            print("  %-36s a2 %08x a3 %08x" % (name(a), a2, a3))
        break
else:
    print("no stray write")
