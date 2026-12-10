"""The bound tune's bytes without and with its schedule. usage: sizes.py tune... (MAP=1)."""
import sys
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/deeper/tools')
from common import *
t.MOST_FRAMES = 120
defs = [t.MAP_ON] if os.environ.get('MAP') == '1' else []
plain, buffered = t.build(defs), t.build(defs + [t.BUF_ON])
for path in sys.argv[1:]:
    file, _ = t.convert(path, WORK)
    bound = t.bind(file, WORK)
    s = t.scheduled(path, WORK, plain, buffered, file, bound)
    tune = t.Tune(bound, WORK)
    print('%s: R %d, bound %d bytes, with the schedule %s' % (
        os.path.basename(path)[:40], tune.R, len(bound), len(s) if s else 'none'))
