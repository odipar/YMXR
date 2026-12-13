"""Probe tunes of the five open cases of decision 28 (#473, a28/notes.md,
Open), not part of the rig: mkn.py [names], into v40/tunes/a28. Each tune
plays 12 rows at 50 Hz, L 49,152 MFP cycles; a source of R rows that
plays once from a start at a play call halts at its tick R T past it."""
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


def falls(rows):
    return ("fall%d" % rows, list(range(rows - 1, -1, -1)), None)


def loop(rows):
    return ("loop%d" % rows, list(range(rows)), 0)


def start(source, rate, cut=None, target=8, tr=1, pr=1, deferred=0, mapping=0):
    return ("start", source, target, rate[0], rate[1], tr, pr, deferred, mapping, cut)


cases = []
# the halt of a source of R rows at R T past its start, 48 MFP cycles past
# the next play call: T 4,100 (50, 82) and 12 rows; the rows 11 and 13
# around it
for R in (11, 12, 13):
    cases.append(("h%d a halt %d rows at 50 x 82" % (R, R), [falls(R)], {
        "A": {0: start(1, (50, 82))}}))
square = ("square", [15, 0], 0)
# a switch 96 MFP cycles past the play call of frame 2: the source of 24
# rows at T 4,100 (50, 82) reads its last row at 98,400, 2 L + 96, and
# the start armed in frame 1 switches there
fall = falls(24)
cases.append(("s1 a switch 96 past a call", [fall, square], {
    "A": {0: start(1, (50, 82)), 1: start(2, (200, 200), deferred=1)}}))
# case 1: the frame of the test writes the effect's timer after the test,
# a retune at row 2
cases.append(("c1 a retune in the frame of a switch's test", [fall, square], {
    "A": {0: start(1, (50, 82)), 1: start(2, (200, 200), deferred=1),
          2: ("retune", 200, 150, 0, 0)}}))
# case 2: an arming of the same effect in the frame of the test, whose
# running source, the square after the switch, reads its last row within
# G of the call: the square at T 2,400 (200, 12), 4,800 (200, 24)
for k, count in (("a", 12), ("b", 24), ("c", 3)):
    cases.append(("c2%s an arming in the frame of a switch's test, 200 x %d" % (k, count),
                  [fall, square, falls(4)], {
        "A": {0: start(1, (50, 82)), 1: start(2, (200, count), deferred=1),
              2: start(3, (200, 200), deferred=1)}}))
# case 4: copy from frame on the effect in the frame of the test
cases.append(("c4 copy from frame in the frame of a switch's test", [fall, square], {
    "A": {0: start(1, (50, 82)), 1: start(2, (200, 200), deferred=1),
          2: start(0, (200, 200), cut=(0, 0))}}))
# case 4 with a stop of the effect in the frame of the test, whose claim
# restores the vector where the claims are filled in (-restore)
cases.append(("c4s a stop in the frame of a switch's test", [fall, square], {
    "A": {0: start(1, (50, 82)), 1: start(2, (200, 200), deferred=1), 2: ("stop",),
          6: start(1, (50, 82))}}))
# case 5: Timer C's switch near the call of frame 2, and a start of Timer
# D in that frame, which writes D's bits of $FA1D
cases.append(("c5 Timer D written in the frame of Timer C's switch test",
              [fall, square, loop(4)], {
    "C": {0: start(1, (50, 82), target=9), 1: start(2, (200, 200), target=9, deferred=1)},
    "D": {2: start(3, (200, 100), target=10)}}))
out = os.path.join(W, 'v40', 'tunes', 'a28')
if wanted:
    cases = [c for c in cases if c[0].split()[0] in wanted]
for title, sources, timers, *more in cases:
    tune = t.effects_tune(title, 12, sources, timers, cuts=True,
                          copies=title.startswith("c4"))
    at, version = t.built(title.split()[0], tune, checked=False)
    shutil.copy(at, os.path.join(out, title.split()[0] + '.ymxr'))
    shutil.rmtree(os.path.dirname(at), ignore_errors=True)
    print(title, version)
