"""Probe tunes of the list of a start the model has not read (#473,
decision 19), not part of the rig: mkp.py, into z2/tunes. A source that
plays once halts before the next frame's play call, and a recut in that
frame finds the timer stopped."""
import sys, os, shutil, tempfile
Z = '/Users/rapido/git/YMXR-473-work/z2'
os.makedirs(Z + '/tmp', exist_ok=True)
os.environ['TMPDIR'] = Z + '/tmp'
os.environ['YMXR_JVM_FLAGS'] = '-Djava.io.tmpdir=' + Z + '/tmp'
tempfile.tempdir = Z + '/tmp'
os.environ['DTX_REPO'] = os.path.expanduser('~/git/DTX')
os.environ['DTX_WRITE'] = os.path.expanduser('~/git/DTX/bin/dtx-write')
wanted = sys.argv[1:]
sys.argv = ['x', '-map']
sys.path.insert(0, Z + '/tree/68k/test/emu')
import test_ymxr as t
fall = ("fall", list(range(15, -1, -1)), None)
slow, mid, quick = (200, 200), (100, 100), (50, 64)
V10 = [k * 10 // 15 for k in range(16)]
maps = [("V10", V10), ("keys", [k % 32 for k in range(256)])]
def start(source, cut=None, target=8, rate=slow, tr=1, pr=1, deferred=0, mapping=0):
    return ("start", source, target, rate[0], rate[1], tr, pr, deferred, mapping, cut)
def recut(first, last):
    return ("recut", first, last)
cases = [
    ("p1 recuts after the halt of a start under a cut", [fall], {
        "A": {0: start(1, (0, 2), rate=quick), 1: recut(0, 15), 2: recut(1, 9),
              4: ("stop",)}}),
    ("p2 a recut after the halt of a start under a cut", [fall], {
        "A": {0: start(1, (0, 2), rate=quick), 1: recut(0, 15), 3: ("stop",)}}),
    ("p3 a recut after the halt of a start of the whole table", [fall], {
        "A": {0: start(1, None, rate=quick), 2: recut(0, 9), 4: ("stop",)}}),
    ("p4 a move to cnt and then recuts across the halt", [fall], {
        "A": {0: start(1, None, rate=quick), 1: recut(2, 14), 2: recut(0, 15),
              3: recut(5, 15), 5: ("stop",)}}),
    ("p5 a resolve after the halt of a start under a cut", [fall], {
        "A": {0: start(1, (0, 3), rate=mid), 1: recut(0, 15), 2: recut(1, 9),
              3: recut(0, 15), 4: recut(1, 9), 5: recut(0, 15), 6: recut(1, 9),
              7: recut(0, 15), 8: recut(1, 9), 10: ("stop",)}}),
    ("p6 a resolve after the halt of a start under cut 0", [fall], {
        "A": {0: start(1, (0, 3), rate=mid), 1: recut(0, 15), 2: recut(0, 15),
              6: ("stop",)},
        "B": {0: start(1, None, target=9, rate=quick), 1: recut(1, 14), 2: recut(0, 15),
              6: ("stop",)}}),
    ("p7 a remap after the halt of a start under a cut", [fall], {
        "A": {0: start(1, (0, 3), rate=mid, mapping=[1]), 1: recut(0, 15),
              2: ("remap", [2]), 6: ("stop",)}}, maps),
]
loop = ("loop", list(range(15, -1, -1)), 4)
cases += [
    ("p8 a remap of a start under cut 0", [fall], {
        "A": {0: start(1, None, rate=slow), 1: ("remap", [1]), 2: recut(2, 14),
              4: ("stop",)}}, maps[:1]),
    ("p9 a place reset of a start under cut 0", [fall], {
        "A": {0: start(1, None, rate=slow), 2: ("retune", 200, 200, 0, 1),
              3: recut(3, 12), 5: ("stop",)}}),
    ("p10 a start under cut 0 at the running row", [fall], {
        "A": {0: start(1, None, rate=slow), 2: start(1, None, rate=slow, pr=0),
              3: recut(1, 9), 5: ("stop",)}}),
    ("p11 a deferred start under cut 0", [fall], {
        "A": {0: start(1, None, rate=quick, deferred=1), 1: recut(2, 14),
              2: start(1, None, rate=quick, deferred=1), 3: recut(0, 15), 5: ("stop",)}}),
    ("p12 recuts of a looping source under cut 0", [loop], {
        "A": {0: start(1, None, rate=mid), 1: recut(2, 14), 2: recut(0, 15),
              4: ("stop",)}}),
]
cases += [
    ("p13 a move to cnt while a deferred start is pending", [loop], {
        "A": {0: start(1, None, rate=mid), 1: start(1, None, rate=mid, deferred=1),
              2: recut(2, 14), 3: recut(0, 15), 6: ("stop",)}}),
    ("p14 a deferred start of a source that plays once under cut 0", [fall, loop], {
        "A": {0: start(2, None, rate=mid), 1: start(1, None, rate=quick, deferred=1),
              3: recut(2, 14), 4: recut(0, 15), 7: ("stop",)}}),
]
if wanted:
    cases = [c for c in cases if c[0].split()[0] in wanted]
out = os.path.join(Z, 'tunes')
os.makedirs(out, exist_ok=True)
for title, sources, timers, *more in cases:
    through = next((one for one in more if isinstance(one, list)), None)
    tune = t.effects_tune(title, 12, sources, timers, cuts=True, transformations=through)
    at, version = t.built(title.split()[0], tune, checked=False)
    shutil.copy(at, os.path.join(out, title.split()[0] + '.ymxr'))
    shutil.rmtree(os.path.dirname(at), ignore_errors=True)
    print(title, version)
