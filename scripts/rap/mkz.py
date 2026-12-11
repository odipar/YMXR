"""Spot tunes of the resolve of recuts (#473, decision 18), not part of
the rig: mkz.py, into rap/tunes/z."""
import sys, os, shutil, tempfile
R = '/private/tmp/claude-504/s/030295990810/scratchpad/rap'
os.environ['TMPDIR'] = R + '/tmp'
os.environ['YMXR_JVM_FLAGS'] = '-Djava.io.tmpdir=' + R + '/tmp'
tempfile.tempdir = R + '/tmp'
os.environ['DTX_REPO'] = os.path.expanduser('~/git/DTX')
os.environ['DTX_WRITE'] = os.path.expanduser('~/git/DTX/bin/dtx-write')
sys.argv = ['x', '-map']
sys.path.insert(0, R + '/tree/68k/test/emu')
import test_ymxr as t
fall = ("fall", list(range(15, -1, -1)), None)
cfall = ("cfall", [200, 150, 100, 50, 25, 20, 15, 10], None)
kf = ("kf", [200, 100, 50, 25, 130, 60, 30, 90], None)
V10 = [k * 10 // 15 for k in range(16)]
maps = [("V10", V10), ("keys", [k % 32 for k in range(256)])]
slow, mid, quick = (200, 200), (100, 100), (50, 64)
def start(source, cut=None, target=8, rate=slow, tr=1, pr=1, deferred=0, mapping=0):
    return ("start", source, target, rate[0], rate[1], tr, pr, deferred, mapping, cut)
def recut(first, last):
    return ("recut", first, last)
cases = [
    ("z1 six recuts in a row, the fifth past a full list", [fall], {
        "A": {0: start(1, (2, 12)), 1: recut(0, 12), 2: recut(3, 9), 3: recut(0, 15),
              4: recut(5, 14), 5: recut(1, 8), 6: recut(2, 13), 9: recut(0, 15)},
        "B": {0: start(1, (0, 10), target=9, rate=mid), 1: recut(4, 15), 2: recut(0, 6),
              3: recut(2, 9), 4: recut(0, 15), 5: recut(3, 7), 6: recut(0, 12)}}),
    ("z2 recuts and then a remap, which resolves them", [fall, fall], {
        "A": {0: start(2, (1, 12), target=9, mapping=[1]), 1: recut(0, 15), 2: recut(2, 9),
              3: ("remap", [2]), 5: recut(0, 13), 6: recut(1, 14), 7: ("remap", [1])},
        "B": {0: start(2, (2, 13), target=8, mapping=[1], rate=mid), 1: recut(0, 15),
              2: ("remap", 0), 3: recut(3, 9), 4: ("remap", [1])}}, maps),
    ("z3 recuts and then a stop, a retune and a start", [fall, cfall], {
        "A": {0: start(1, (2, 12)), 1: recut(0, 15), 2: recut(1, 9), 4: ("stop",),
              6: start(1, (0, 9)), 7: recut(3, 15), 8: recut(0, 4)},
        "B": {0: start(1, (0, 10), target=9), 1: recut(2, 15), 2: recut(0, 8),
              5: ("retune", 200, 200, 1, 0), 7: recut(0, 15)},
        "D": {0: start(2, (1, 6), target=11, rate=mid), 1: recut(0, 7), 2: recut(2, 5),
              3: start(2, (0, 7), target=11, rate=mid), 4: recut(1, 6)}}),
    ("z4 recuts across the halt of a quick source", [fall], {
        "A": {0: start(1, (0, 15), rate=quick), 1: recut(2, 14), 2: recut(0, 15),
              3: recut(5, 15), 4: recut(0, 9), 6: recut(0, 15)},
        "C": {0: start(1, (3, 12), target=9, rate=mid), 1: recut(0, 15), 2: recut(1, 6),
              3: recut(0, 15), 4: recut(2, 15)}}),
]
out = os.path.join(R, 'tunes', 'z')
os.makedirs(out, exist_ok=True)
for title, sources, timers, *more in cases:
    through = next((one for one in more if isinstance(one, list)), None)
    tune = t.effects_tune(title, 12, sources, timers, cuts=True, transformations=through)
    at, version = t.built(title.split()[0], tune, checked=False)
    shutil.copy(at, os.path.join(out, title.split()[0] + '.ymxr'))
    shutil.rmtree(os.path.dirname(at), ignore_errors=True)
    print(title, version)
