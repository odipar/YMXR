"""F as -split measures it, on the reference tune and on the tunes named: usage fmeasure.py frames [tune...] (ABS=1, MAP=1)."""
import sys
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s3d/tools')
from common import *
t.PCREL = os.environ.get('ABS') != '1'
sys.path.insert(0, os.path.join(t.DTX_REPO, '68k', 'test', 'emu'))
import test_dtx
t.with_movep(test_dtx)
defs = ['-dYMXR_PCREL=0'] if not t.PCREL else []
if os.environ.get('MAP') == '1':
    defs.append(t.MAP_ON)
plain, buffered = t.build(defs), t.build(defs + [t.BUF_ON])
t.MOST_FRAMES = int(sys.argv[1])
for p in [t.split_reference()] + sys.argv[2:]:
    run = t.split_tune(p, WORK, plain, buffered, test_dtx)
    if isinstance(run, str):
        print(os.path.basename(p), run); continue
    fixed = run[3]
    print('%-40s F %s over %d frames, most %s' % (os.path.basename(p)[:40], min(fixed) if fixed else None, len(fixed), max(fixed) if fixed else None))
