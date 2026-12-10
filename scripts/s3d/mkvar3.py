"""V9 of pass 3d: four-timers, whose source that plays once has a marker
before its last row (WS_EARLY), with a select written to effect B's
timer in row 7 while that source plays, under s3d/tunes/."""
import sys
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s3d/tools')
from common import *
base = D + '/rig/doc/conformance/tunes/four-timers.ymxr'
file = open(base, 'rb').read()
out = D + '/tunes/v9-four-timers-with-a-select-while-the-marked-source-plays.ymxr'
open(out, 'wb').write(t.edited(file, {(7, 20): 0x84}))
print(out)
