"""Spot fixtures of the refollow (rule 2), not part of the rig: mkspot.py"""
import sys, os, shutil, tempfile
D = '/private/tmp/claude-504/s/030295990810/scratchpad/s4impl'
os.environ['TMPDIR'] = D + '/tmp'
os.environ['YMXR_JVM_FLAGS'] = '-Djava.io.tmpdir=' + D + '/tmp'
tempfile.tempdir = D + '/tmp'
os.environ['DTX_REPO'] = os.path.expanduser('~/git/DTX')
os.environ['DTX_WRITE'] = os.path.expanduser('~/git/DTX/bin/dtx-write')
sys.argv = ['x', '-map']
sys.path.insert(0, os.path.expanduser('~/git/YMXR-473/68k/test/emu'))
import test_ymxr as t
fall = ("fall", list(range(15, -1, -1)), None)
cfall = ("cfall", [200, 150, 100, 50, 25, 20, 15, 10], None)
tonef = ("tonef", [[10, 1], [20, 2], [30, 3], [40, 4], [50, 5], [60, 6], [70, 7], [80, 8]], None)
voicef = ("voicef", [[1, 1, 15], [2, 1, 12], [3, 2, 9], [4, 2, 6], [5, 3, 3], [6, 3, 0]], None)
sq = ("sq", [15, 0], None)
kf = ("kf", [200, 100, 50, 25, 130, 60, 30, 90], None)
V10 = [k * 10 // 15 for k in range(16)]
maps = [("V10", V10), ("keys", [k % 32 for k in range(256)])]
slow, mid = (200, 200), (100, 100)
def start(source, cut=None, target=8, rate=slow, tr=1, pr=1, deferred=0, mapping=0):
    return ("start", source, target, rate[0], rate[1], tr, pr, deferred, mapping, cut)
def recut(first, last):
    return ("recut", first, last)
cases = [
    ("y1 recuts of a fall under the whole table and of a quicker one under a cut", [fall], {
        "A": {0: start(1), 2: recut(3, 8), 5: recut(10, 14)},
        "B": {0: start(1, (1, 14), target=9, rate=mid), 1: recut(2, 15), 2: recut(0, 6),
              3: recut(12, 15)}}),
    ("y2 recuts of a counted source and of a square that play once", [cfall, sq], {
        "A": {0: start(1, (1, 6), target=11), 2: recut(0, 7), 4: recut(3, 5)},
        "D": {0: start(2, target=10), 1: recut(1, 1)}}),
    ("y3 recuts of sources of two and three columns that play once", [tonef, voicef], {
        "A": {0: start(1, (1, 6), target=14), 2: recut(0, 3), 3: recut(2, 7)},
        "B": {0: start(2, (0, 5), target=18), 1: recut(1, 4), 3: recut(0, 5)}}),
    ("y4 recuts of a source through a transformation that plays once", [kf, fall], {
        "A": {0: start(1, (1, 6), target=9, mapping=[2]), 2: recut(0, 7), 4: recut(2, 4)},
        "B": {0: start(2, (2, 13), target=8, mapping=[1], rate=mid), 1: recut(0, 15)}}, maps),
    ("y5 two recuts and a start in one frame", [fall], {
        "A": {0: start(1, (2, 12)), 2: recut(0, 15)},
        "B": {0: start(1, (0, 10), target=9), 2: recut(4, 6)},
        "D": {2: start(1, (3, 9), target=10)}}),
    ("y6 a recut to cut 0 and back", [fall], {
        "A": {0: start(1, (4, 8)), 1: recut(0, 0), 3: recut(5, 15)},
        "B": {0: start(1, (0, 3), target=9), 1: ("recut", 0, 15)}}),
]
for title, sources, timers, *more in cases:
    through = next((one for one in more if isinstance(one, list)), None)
    tune = t.effects_tune(title, 12, sources, timers, cuts=True, transformations=through)
    at, version = t.built(title.split()[0], tune, checked=False)
    shutil.copy(at, os.path.join(D, 'tunes3', title.split()[0] + '.ymxr'))
    shutil.rmtree(os.path.dirname(at), ignore_errors=True)
    print(title, version)
