"""WS_EARLY and the tracked effects after init: usage early.py tune... (MAP=1, ABS=1)."""
import sys
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s3d/tools')
from common import *
t.PCREL = os.environ.get('ABS') != '1'
defs = ['-dYMXR_PCREL=0'] if not t.PCREL else []
if os.environ.get('MAP') == '1':
    defs.append(t.MAP_ON)
plain, buffered = t.build(defs), t.build(defs + [t.BUF_ON])
sym = buffered[1]
for p in sys.argv[1:]:
    pair = t.buffered_pair(p, WORK, plain, buffered, 1)
    if isinstance(pair, str):
        print(os.path.basename(p), pair); continue
    tune, one, other = pair
    ws = t.BUFFERED_WS
    early = other.byte(ws + t.equate('WS_BUF', sym) + t.equate('BF_EARLY', sym))
    trk = [other.byte(ws + t.equate('WS_FX', sym) + e * t.equate('FX_SIZE', sym) + t.equate('FX_TRK', sym)) for e in range(4)]
    print('%-60s early %d tracked %r effects %x' % (os.path.basename(p)[:60], early, trk, tune.effects))
