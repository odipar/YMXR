"""The tune of version 5 for pass 3b, under tunes/: on effect A, a source
that plays once started without bit 5 after a repeating source, each
start after the first with timerReset or placeReset clear, a count
change while the loop plays, a select change while the fall plays and a
select on the halted timer."""
import sys, shutil
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s3d/tools')
from common import *
loop = ("loop of four", [15, 12, 9, 6], 0)
fall = ("fall", list(range(15, -1, -1)), None)
ops = {0: ("start", 1, 8, 50, 100, 1, 1, 0),
       3: ("retune", 50, 120, 0, 0),
       5: ("start", 2, 8, 50, 120, 0, 0, 0),
       12: ("start", 1, 8, 50, 100, 0, 0, 0),
       18: ("start", 2, 8, 50, 100, 1, 0, 0),
       19: ("retune", 64, 100, 0, 0),
       22: ("retune", 50, 100, 0, 0)}
title = "a fall started at the loop's place and phase"
tune = t.effects_tune(title, 24, [loop, fall], {"A": ops})
at, version = t.built("gap", tune)
out = D + '/tunes/gap-a-fall-started-at-the-loop-s-place-and-phase.ymxr'
shutil.copy(at, out)
shutil.rmtree(os.path.dirname(at))
print(out, version)
