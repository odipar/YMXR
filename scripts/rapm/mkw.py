"""Spot tunes of recuts after a deferred start's switch (MARK_SWITCH), not
part of the rig: mkw.py, into rapm/tunes/w."""
import sys, os, shutil, tempfile
M = '/private/tmp/claude-504/s/030295990810/scratchpad/rapm'
os.environ['TMPDIR'] = M + '/tmp'
os.environ['YMXR_JVM_FLAGS'] = '-Djava.io.tmpdir=' + M + '/tmp'
tempfile.tempdir = M + '/tmp'
os.environ['DTX_REPO'] = os.path.expanduser('~/git/DTX')
os.environ['DTX_WRITE'] = os.path.expanduser('~/git/DTX/bin/dtx-write')
sys.argv = ['x', '-map']
sys.path.insert(0, M + '/nt2/68k/test/emu')
import test_ymxr as t
loop = ("loop of sixteen", [k % 4 * 4 + 3 for k in range(16)], 0)
quick = (50, 64)
fall = ("fall", list(range(15, -1, -1)), None)
slow, mid = (200, 200), (100, 100)
def start(source, cut=None, target=8, rate=slow, tr=1, pr=1, deferred=0, mapping=0):
    return ("start", source, target, rate[0], rate[1], tr, pr, deferred, mapping, cut)
def recut(first, last):
    return ("recut", first, last)
cases = [
    ("w1 a fall a switch starts, recut twice, then stopped", [loop, fall], {
        "A": {0: start(1, rate=quick), 2: start(2, deferred=1), 8: recut(0, 12), 10: recut(3, 9),
              13: ("stop",)}}),
    ("w2 a switch that keeps the count, a recut, then a remap", [loop, fall], {
        "A": {0: start(1, rate=quick), 2: start(2, rate=mid, tr=0, deferred=1), 7: recut(2, 13),
              9: ("retune", 100, 100, 1, 0)}}),
    ("w3 a switch, a recut that shortens, a recut after the halt", [loop, fall], {
        "A": {0: start(1, rate=quick), 2: start(2, (1, 14), deferred=1), 7: recut(0, 4), 10: recut(0, 9),
              11: ("retune", 200, 200, 1, 0)}}),
]
for title, sources, timers in cases:
    tune = t.effects_tune(title, 14, sources, timers, cuts=True)
    at, version = t.built(title.split()[0], tune, checked=False)
    shutil.copy(at, os.path.join(M, 'tunes', 'w', title.split()[0] + '.ymxr'))
    shutil.rmtree(os.path.dirname(at), ignore_errors=True)
    print(title, version)
