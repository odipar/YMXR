"""hits.py tune frames name...: the times the buffered map core runs each
routine named over the frames, the advance a frame before each play call."""
import sys, os
sys.path.insert(0, os.path.dirname(__file__))
os.environ['MAP'] = '1'
from common import *
from unicorn import *
t.PCREL = os.environ.get('ABS') != '1'
defs = ([] if t.PCREL else ['-dYMXR_PCREL=0']) + [t.MAP_ON]
plain, buffered = t.build(defs), t.build(defs + [t.BUF_ON])
pair = t.buffered_pair(sys.argv[1], WORK, plain, buffered, t.BUFFERED_AHEAD)
assert not isinstance(pair, str), pair
tune, one, other = pair
names = sys.argv[3:]
count = dict.fromkeys(names, 0)
for n in names:
    at = t.CODE + buffered[1][n]
    def hit(mu, address, size, data, n=n):
        count[n] += 1
    other.mu.hook_add(UC_HOOK_CODE, hit, begin=at, end=at)
while other.call("advance", a0=t.BUFFERED_WS):
    pass
for f in range(int(sys.argv[2])):
    other.call("advance", a0=t.BUFFERED_WS)
    if other.call("play", a0=t.BUFFERED_WS) == 0xFFFFFFFF:
        break
print(os.path.basename(sys.argv[1]), f + 1, count)
