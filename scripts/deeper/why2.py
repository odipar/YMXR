import sys
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/deeper/tools')
from common import *
t.MOST_FRAMES = 60
t.PCREL = os.environ.get('ABS') != '1'
defs = ['-dYMXR_PCREL=0'] if not t.PCREL else []
if os.environ.get('MAP') == '1':
    defs.append(t.MAP_ON)
plain, buffered = t.build(defs), t.build(defs + [t.BUF_ON])
p = sys.argv[1]
file, _ = t.convert(p, WORK)
bound = t.bind(file, WORK)
r = t.buffered_pair(p, WORK, plain, buffered, 1, loaded=bound)
print(r if isinstance(r, str) else 'ok, effects %x' % r[0].effects)
print('converted', len(file), 'bytes')
import hashlib; print(hashlib.md5(file).hexdigest())
