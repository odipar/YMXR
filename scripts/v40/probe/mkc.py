"""Probe tunes of decision 28's case 4 through copy from frame (#473),
not part of the rig: mkc.py [NAMES], into v40/tunes/core2, as
v40/tunes/a28/mkn.py writes c4. Each plays 12 rows at 50 Hz, L 49,152
MFP cycles: Timer A plays a source of 24 rows that plays once at T 4,100
(50 x 82) from row 0, which reads its last row 96 cycles past the play
call of frame 2, and a deferred start of the square at row 1 switches
there. c4d has a deferred start of copy from frame at row 2, the frame
of the switch's test: an arming, whose path in the frame leaves WS_NEARW
as it is. c4p runs copy from frame on Timer A from row 0, a new count at
row 1, which clears the anchor, and a deferred start of a loop at row 2,
which the model then leaves pending (FX_PENDING $FE). c4b runs copy
from frame on Timer A from row 0, and on Timer B the source of 24 rows
from row 0 with a deferred start of the square at row 1, which switches
96 cycles past the play call of frame 2: Timer A's aim comes while Timer
B has a start pending. c4w is c4b with a new count of Timer B at row 9,
a row that reads its record after the switch, before Timer A's row 0.
c4n has a deferred start of copy from frame at row 1 and a new count at
row 2, the frame of the switch's test: under -near the play call of
frame 2 makes the switch, after the frame's read of row 2. c4u is c4n
with a recut of Timer A at row 2, a row that leaves the timer as it is.
c4v has the recut at row 3 and c4t the new count at row 3, rows after
the switch under -ticked. TREE is the tree whose converter writes
them."""
import os
import shutil
import sys
import tempfile
W = '/Users/rapido/git/YMXR-473-work'
T = os.environ.get('TREE', W + '/v40/core2')
TMP = W + '/s3/tmp'
os.makedirs(TMP, exist_ok=True)
os.environ['TMPDIR'] = TMP
os.environ['YMXR_JVM_FLAGS'] = '-Djava.io.tmpdir=' + TMP
tempfile.tempdir = TMP
os.environ['DTX_REPO'] = os.path.expanduser('~/git/DTX')
os.environ['DTX_WRITE'] = os.path.expanduser('~/git/DTX/bin/dtx-write')
wanted = sys.argv[1:]
sys.argv = ['x', '-map']
sys.path.insert(0, T + '/68k/test/emu')
os.chdir(T + '/68k/test/emu')
import test_ymxr as t


def start(source, rate, cut=None, target=8, tr=1, pr=1, deferred=0, mapping=0):
    return ("start", source, target, rate[0], rate[1], tr, pr, deferred, mapping, cut)


fall = ("fall24", list(range(23, -1, -1)), None)
square = ("square", [15, 0], 0)
loop = ("loop4", [3, 7, 11, 15], 0)
cases = [
    ("c4d a deferred start of copy from frame in the frame of a switch's test",
     [fall, square], {
         "A": {0: start(1, (50, 82)), 1: start(2, (200, 200), deferred=1),
               2: start(0, (200, 200), cut=(0, 0), deferred=1)}}),
    ("c4p a deferred start the model leaves pending over copy from frame", [loop], {
        "A": {0: start(0, (200, 200), cut=(0, 0)), 1: ("retune", 200, 100, 0, 0),
              2: start(1, (200, 100), deferred=1)}}),
    ("c4b an aim of copy from frame while another timer has a start pending",
     [fall, square], {
         "A": {0: start(0, (200, 200), cut=(0, 0))},
         "B": {0: start(1, (50, 82), target=9),
               1: start(2, (200, 200), target=9, deferred=1)}}),
    ("c4n a row of the effect in the frame of the switch's test",
     [fall], {
         "A": {0: start(1, (50, 82)), 1: start(0, (200, 200), cut=(0, 0), deferred=1),
               2: ("retune", 200, 200, 0, 0)}}),
    ("c4u a recut of the effect in the frame of the switch's test",
     [fall], {
         "A": {0: start(1, (50, 82)), 1: start(0, (200, 200), cut=(0, 0), deferred=1),
               2: ("recut", 0, 0)}}),
    ("c4v a recut of the effect in the frame after the switch",
     [fall], {
         "A": {0: start(1, (50, 82)), 1: start(0, (200, 200), cut=(0, 0), deferred=1),
               3: ("recut", 0, 0)}}),
    ("c4t a new count of the effect in the frame after the switch",
     [fall], {
         "A": {0: start(1, (50, 82)), 1: start(0, (200, 200), cut=(0, 0), deferred=1),
               3: ("retune", 200, 200, 0, 0)}}),
    ("c4w the plain player's aim after another timer's row past its switch",
     [fall, square], {
         "A": {0: start(0, (200, 200), cut=(0, 0))},
         "B": {0: start(1, (50, 82), target=9),
               1: start(2, (200, 200), target=9, deferred=1),
               9: ("retune", 200, 200, 0, 0)}}),
]
out = os.path.join(W, 'v40', 'tunes', 'core2')
if wanted:
    cases = [c for c in cases if c[0].split()[0] in wanted]
for title, sources, timers in cases:
    tune = t.effects_tune(title, 12, sources, timers, cuts=True, copies=True)
    at, version = t.built(title.split()[0], tune, checked=False)
    shutil.copy(at, os.path.join(out, title.split()[0] + '.ymxr'))
    shutil.rmtree(os.path.dirname(at), ignore_errors=True)
    print(title, version)
