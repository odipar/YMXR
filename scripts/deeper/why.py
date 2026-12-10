import sys
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/deeper/tools')
from common import *
t.MOST_FRAMES = 60
t.PCREL = os.environ.get('ABS') != '1'
defs = ['-dYMXR_PCREL=0'] if not t.PCREL else []
if os.environ.get('MAP') == '1':
    defs.append(t.MAP_ON)
plain, buffered = t.build(defs), t.build(defs + [t.BUF_ON])
for p in sys.argv[1:]:
    r = t.buffered_pair(p, WORK, plain, buffered, 1)
    print(os.path.basename(p)[:12], r if isinstance(r, str) else 'ok')
    if not isinstance(r, str):
        print('effects', hex(r[0].effects))
