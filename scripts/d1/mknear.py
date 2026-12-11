"""Fixtures of decision 1 (#473): a start in a frame whose test waits, so
the started timer's halt comes up to the wait later than the model puts
it. A fall of 16 rows at 200 by 200 halts 640,000 cycles after its
start, 1,024 past the play call 13 frames on at 50 Hz: frame 13 tests
the halt and waits. mknear.py writes d1/tunes."""
import sys, os, shutil, tempfile, re
D = '/Users/rapido/git/YMXR-473-work/d1'
os.environ['TMPDIR'] = D + '/tmp'
os.environ['YMXR_JVM_FLAGS'] = '-Djava.io.tmpdir=' + D + '/tmp'
tempfile.tempdir = D + '/tmp'
os.environ['DTX_REPO'] = os.path.expanduser('~/git/DTX')
os.environ['DTX_WRITE'] = os.path.expanduser('~/git/DTX/bin/dtx-write')
sys.argv = ['x']
sys.path.insert(0, os.path.expanduser('~/git/YMXR-473/68k/test/emu'))
import test_ymxr as t
fall = ("fall", list(range(15, -1, -1)), None)
square = ("square", [15, 0], 0)
slow, quick = (200, 200), (50, 100)
def start(source, target=8, rate=slow, tr=1, pr=1, deferred=0):
    return ("start", source, target, rate[0], rate[1], tr, pr, deferred)
cases = [
    ("near a fall started in a frame that waits", [fall],
     {"A": {0: start(1)}, "B": {13: start(1, target=9)}}),
    ("near a fall started again in the frame that waits for its halt", [fall],
     {"A": {0: start(1), 13: start(1)}, "D": {13: start(1, target=10)}}),
    ("near a square deferred after a fall in a frame that waits", [fall, square],
     {"A": {0: start(1)}, "B": {13: start(1, target=9), 14: start(2, target=9, deferred=1)}}),
]
for title, sources, timers in cases:
    tune = t.effects_tune(title, 40, sources, timers)
    at, version = t.built(re.sub(r"[^a-z]+", "-", title), tune)
    shutil.copy(at, os.path.join(D, 'tunes', re.sub(r"[^a-z]+", "-", title) + '.ymxr'))
    shutil.rmtree(os.path.dirname(at), ignore_errors=True)
    print(title, version)
