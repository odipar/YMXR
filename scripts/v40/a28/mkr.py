"""Probe tunes of the reads of a select the model answers otherwise than
the timer (brief-a28.md, step 3), not part of the rig: mkr.py [names],
into v40/tunes/a28. A start of a source of 16 rows under the cut (0, 2)
at T 3,200 (50, 64) halts in its frame, and the recut of the next frame
reads the select of a start the model has not read (buffer.S,
ymxr_bxsel), which answers that the timer counts; the rows after it
start the timer again or recut it, and in r5 and r6 a select of T 51,000
(200, 255) runs the restarted timer into the frame of the next recut.
u1 and u2 start the source without the place's reset, a start the model
does not follow (emits.S, EMARK), then recut or remap it after its halt."""
import os
import shutil
import sys
import tempfile
W = '/Users/rapido/git/YMXR-473-work'
T = W + '/v40/rigtools'
os.environ['TMPDIR'] = W + '/v40/tmp'
os.environ['YMXR_JVM_FLAGS'] = '-Djava.io.tmpdir=' + W + '/v40/tmp'
tempfile.tempdir = W + '/v40/tmp'
os.environ['DTX_REPO'] = os.path.expanduser('~/git/DTX')
os.environ['DTX_WRITE'] = os.path.expanduser('~/git/DTX/bin/dtx-write')
wanted = sys.argv[1:]
sys.argv = ['x', '-map']
sys.path.insert(0, T + '/68k/test/emu')
os.chdir(T + '/68k/test/emu')
import test_ymxr as t

fall = ("fall", list(range(15, -1, -1)), None)
quick, slow = (50, 64), (200, 200)
V10 = [k * 10 // 15 for k in range(16)]
maps = [("V10", V10)]


def start(source, rate, cut=None, target=8, tr=1, pr=1, deferred=0, mapping=0):
    return ("start", source, target, rate[0], rate[1], tr, pr, deferred, mapping, cut)


def recut(first, last):
    return ("recut", first, last)


cases = [
    ("r1 a recut after the halt, then a select that starts the timer again", [fall], {
        "A": {0: start(1, quick, (0, 2)), 1: recut(0, 15), 2: ("retune", 50, 64, 0, 0),
              3: recut(1, 9), 5: ("stop",)}}),
    ("r2 two recuts after the halt, then a select and a place reset", [fall], {
        "A": {0: start(1, quick, (0, 2)), 1: recut(0, 15), 2: recut(1, 9),
              3: ("retune", 50, 64, 0, 1), 4: recut(2, 12), 6: ("stop",)}}),
    ("r3 recuts of a start the model has not read on a counting timer", [fall], {
        "A": {0: start(1, slow), 1: recut(2, 14), 2: recut(0, 15),
              3: ("retune", 100, 100, 0, 0), 5: recut(1, 9), 8: ("stop",)}}),
    ("r5 a recut after the halt, then a slow select and a place reset, then a recut",
     [fall], {
        "A": {0: start(1, quick, (0, 2)), 1: recut(0, 15), 2: ("retune", 200, 255, 0, 1),
              3: recut(1, 9), 6: ("stop",)}}),
    ("r6 r5 through a mapping", [fall], {
        "A": {0: start(1, quick, (0, 2), mapping=[1]), 1: recut(0, 15),
              2: ("retune", 200, 255, 0, 1), 3: recut(1, 9), 6: ("stop",)}}, maps),
    ("u1 a recut after the halt of a start that leaves the place", [fall], {
        "A": {0: start(1, quick, (0, 2), pr=0), 1: recut(0, 15), 3: ("stop",)}}),
    ("u2 a remap after the halt of a start that leaves the place, then a select", [fall], {
        "A": {0: start(1, quick, (0, 2), pr=0, mapping=[1]), 1: ("remap", 0),
              2: ("retune", 200, 255, 0, 1), 5: ("stop",)}}, maps),
    ("r4 r1 through a mapping", [fall], {
        "A": {0: start(1, quick, (0, 2), mapping=[1]), 1: recut(0, 15),
              2: ("retune", 50, 64, 0, 0), 3: recut(1, 9), 5: ("stop",)}}, maps),
]
out = os.path.join(W, 'v40', 'tunes', 'a28')
if wanted:
    cases = [c for c in cases if c[0].split()[0] in wanted]
for title, sources, timers, *more in cases:
    through = next((one for one in more if isinstance(one, list)), None)
    tune = t.effects_tune(title, 12, sources, timers, cuts=True, transformations=through)
    at, version = t.built(title.split()[0], tune, checked=False)
    shutil.copy(at, os.path.join(out, title.split()[0] + '.ymxr'))
    shutil.rmtree(os.path.dirname(at), ignore_errors=True)
    print(title, version)
