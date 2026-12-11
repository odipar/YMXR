"""cx.py tune [frames]: frames of the plain and the buffered map core, no
ticks, and the frames whose copy_state has an aimed handler, on each."""
import sys, os
sys.path.insert(0, os.path.dirname(__file__))
os.environ['MAP'] = '1'
from common import *
t.PCREL = os.environ.get('ABS') != '1'
t.PERF = os.environ.get('PERF') == '1'
defs = ([] if t.PCREL else ['-dYMXR_PCREL=0']) + (['-dYMXR_PERF=1'] if t.PERF else []) + [t.MAP_ON]
plain, buffered = t.build(defs), t.build(defs + [t.BUF_ON])
pair = t.buffered_pair(sys.argv[1], WORK, plain, buffered, t.BUFFERED_AHEAD)
assert not isinstance(pair, str), pair
tune, one, other = pair
while other.call("advance", a0=t.BUFFERED_WS):
    pass
aimed = [0, 0]
differ = 0
for f in range(int(sys.argv[2]) if len(sys.argv) > 2 else 200):
    other.call("advance", a0=t.BUFFERED_WS)
    a = one.call("play", a0=t.BUFFERED_WS)
    b = other.call("play", a0=t.BUFFERED_WS)
    s1, s2 = t.copy_state(one, plain[1]), t.copy_state(other, buffered[1])
    aimed[0] += any(x is not None for x in s1[1])
    aimed[1] += any(x is not None for x in s2[1])
    if s1 != s2:
        differ += 1
        if differ < 4:
            print("frame", f, s1, s2)
    if a == 0xFFFFFFFF:
        break
print("frames", f + 1, "aimed plain", aimed[0], "buffered", aimed[1], "differ", differ)
