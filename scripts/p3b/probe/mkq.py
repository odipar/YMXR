"""Probe tunes of the rows of pass 3b (#473), not part of the rig: mkq.py,
into p3b/tunes. Each changes the timer of a followed source that plays
once without a start."""
import sys, os, shutil, tempfile
W = '/Users/rapido/git/YMXR-473-work/p3b'
os.makedirs(W + '/tmp', exist_ok=True)
os.environ['TMPDIR'] = W + '/tmp'
os.environ['YMXR_JVM_FLAGS'] = '-Djava.io.tmpdir=' + W + '/tmp'
tempfile.tempdir = W + '/tmp'
os.environ['DTX_REPO'] = os.path.expanduser('~/git/DTX')
os.environ['DTX_WRITE'] = os.path.expanduser('~/git/DTX/bin/dtx-write')
wanted = sys.argv[1:]
sys.argv = ['x', '-map']
sys.path.insert(0, W + '/tree/68k/test/emu')
import test_ymxr as t
fall = ("fall", list(range(15, -1, -1)), None)
loop = ("loop", list(range(15, -1, -1)), 4)
short = ("short", list(range(10)), None)
slow, mid, quick = (200, 200), (100, 100), (50, 64)
def start(source, cut=None, target=8, rate=slow, tr=1, pr=1, deferred=0, mapping=0):
    return ("start", source, target, rate[0], rate[1], tr, pr, deferred, mapping, cut)
def retune(by, count, tr=0, pr=0):
    return ("retune", by, count, tr, pr)
cases = [
    ("q1 a select on a running timer", [fall], {
        "A": {0: start(1), 2: retune(64, 200), 4: retune(16, 200), 7: ("stop",)}}),
    ("q2 a count on a running timer", [fall], {
        "A": {0: start(1), 2: retune(200, 100), 4: retune(200, 250), 8: ("stop",)}}),
    ("q3 a stop and a select after it", [fall], {
        "A": {0: start(1), 2: ("stop",), 4: retune(200, 200), 6: retune(200, 60),
              7: retune(100, 60), 10: ("stop",)}}),
    ("q4 a select after the halt", [fall], {
        "A": {0: start(1, rate=quick), 3: retune(50, 64), 5: retune(50, 100, 1, 0),
              8: ("stop",)}}),
    ("q5 a stop and the timer's reset after it", [fall], {
        "A": {0: start(1), 2: ("stop",), 4: retune(64, 120, 1, 0), 6: retune(64, 120, 0, 1),
              9: ("stop",)}}),
    ("q6 a select and the place's reset under a cut", [fall], {
        "A": {0: start(1, (2, 13)), 2: retune(100, 200, 0, 1), 3: ("recut", 0, 9),
              5: retune(100, 90), 6: ("recut", 4, 15), 9: ("stop",)}}),
    ("q7 a stop of a source that loops and a select after it", [loop, fall], {
        "A": {0: start(1), 2: ("stop",), 4: retune(64, 200), 8: ("stop",)},
        "B": {0: start(2, rate=mid), 3: retune(64, 100), 5: retune(64, 40)}}),
    ("q8 the gap with the timer's reset", [fall, short], {
        "A": {0: start(1), 2: start(2, tr=1, pr=0), 6: ("stop",)}}),
    ("q9 the gap without a reset", [fall, short], {
        "A": {0: start(1), 2: start(2, rate=(64, 200), tr=0, pr=0), 5: start(1, tr=0, pr=0),
              9: ("stop",)}}),
    ("q10 the gap with the place's reset", [fall], {
        "A": {0: start(1), 2: start(1, rate=(100, 200), tr=0, pr=1), 7: ("stop",)}}),
    ("q11 the gap under a cut", [fall, short], {
        "A": {0: start(1), 3: start(1, (1, 6), tr=1, pr=0), 5: start(2, (2, 9), tr=0, pr=0),
              9: ("stop",)}}),
    ("q12 the gap after a stop and after the halt", [fall, short], {
        "A": {0: start(1), 2: ("stop",), 4: start(2, tr=0, pr=0), 8: start(1, tr=1, pr=0),
              11: ("stop",)}}),
]
if wanted:
    cases = [c for c in cases if c[0].split()[0] in wanted]
out = os.path.join(W, 'tunes')
os.makedirs(out, exist_ok=True)
for title, sources, timers, *more in cases:
    tune = t.effects_tune(title, 12, sources, timers, cuts=True)
    at, version = t.built(title.split()[0], tune, checked=False)
    shutil.copy(at, os.path.join(out, title.split()[0] + '.ymxr'))
    shutil.rmtree(os.path.dirname(at), ignore_errors=True)
    print(title, version)
