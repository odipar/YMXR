"""Probe tunes of 0.40.0's core (#473), not part of the rig: mkv.py
[NAMES], into v40/tunes, written as p3b/probe/mkq.py writes q1 to q12.
Each has a row of pass 3b that 0.39.0 leaves unfollowed or reads
otherwise than the timer: n1 to n6 a near halt at a row (decision 1); g1
to g5 the gap to a square and to a source of one row (decision 2); d1 to
d4 a deferred start after a row of pass 3b (decision 3); e1 to e4 a
source with a marker before its last row (decision 6), whose marker the
script sets in the file the converter writes. The probes of g, d and e
are of step 4 of the brief, which 0.40.0 leaves out, and go into
v40/tunes/step4. TREE is the tree whose converter writes them."""
import sys, os, shutil, tempfile
W = '/Users/rapido/git/YMXR-473-work/v40'
T = os.environ.get('TREE', '/private/tmp/claude-504/s/030295990810/scratchpad/b39')
TMP = os.environ.get('TMPDIR', '/private/tmp/claude-504/s/030295990810/scratchpad/tmp')
os.makedirs(TMP, exist_ok=True)
os.environ['TMPDIR'] = TMP
os.environ['YMXR_JVM_FLAGS'] = '-Djava.io.tmpdir=' + TMP
tempfile.tempdir = TMP
os.environ['DTX_REPO'] = os.path.expanduser('~/git/DTX')
os.environ['DTX_WRITE'] = os.path.expanduser('~/git/DTX/bin/dtx-write')
wanted = sys.argv[1:]
sys.argv = ['x', '-map']
sys.path.insert(0, T + '/68k/test/emu')
import test_ymxr as t
fall = ("fall", list(range(15, -1, -1)), None)
short = ("short", list(range(10)), None)
square = ("square", [15, 0], 0)
one = ("one row", [11], 0)
slow, mid = (200, 200), (100, 100)
# 16 ticks of 50 times 123 cycles: the last, which halts the timer, 96
# cycles past the play call of the second frame after the start
near = (50, 123)


def start(source, cut=None, target=8, rate=slow, tr=1, pr=1, deferred=0, mapping=0):
    return ("start", source, target, rate[0], rate[1], tr, pr, deferred, mapping, cut)


def retune(by, count, tr=0, pr=0):
    return ("retune", by, count, tr, pr)


cases = [
    ("n1 a select at a row with the halt near after its play call", [fall], {
        "A": {0: start(1, rate=near), 2: retune(64, 123), 6: ("stop",)}}),
    ("n2 a count at a row with the halt near after its play call", [fall], {
        "A": {0: start(1, rate=near), 2: retune(50, 200), 6: ("stop",)}}),
    ("n3 a stop at a row with the halt near after its play call", [fall], {
        "A": {0: start(1, rate=near), 2: ("stop",), 4: retune(50, 123), 8: ("stop",)}}),
    ("n4 the timer's reset at a row with the halt near after its play call", [fall], {
        "A": {0: start(1, rate=near), 2: retune(64, 100, 1, 0), 8: ("stop",)}}),
    ("n5 the gap at a row with the halt near after its play call", [fall, short], {
        "A": {0: start(1, rate=near), 2: start(2, rate=(64, 123), tr=0, pr=0), 8: ("stop",)}}),
    ("n6 a select at a row with the halt near after its play call, after a row", [fall], {
        "A": {0: start(1, rate=near), 1: retune(50, 123), 2: retune(64, 123), 6: ("stop",)}}),
    ("g1 the gap to a square", [fall, square], {
        "A": {0: start(1), 3: start(2, tr=0, pr=0), 6: retune(64, 200), 8: ("stop",)}}),
    ("g2 the gap to a source of one row", [fall, one], {
        "A": {0: start(1), 3: start(2, tr=0, pr=0), 6: retune(64, 200), 8: ("stop",)}}),
    ("g3 the gap to a square with the timer's reset", [fall, square], {
        "A": {0: start(1), 3: start(2, rate=mid, tr=1, pr=0), 8: ("stop",)}}),
    ("g4 the gap to a square and the gap back", [fall, square], {
        "A": {0: start(1, rate=mid), 2: start(2, rate=mid, tr=0, pr=0),
              5: start(1, rate=mid, tr=0, pr=0), 11: ("stop",)}}),
    ("g5 the gap to a source of one row and the gap back", [fall, one], {
        "A": {0: start(1, rate=mid), 2: start(2, rate=mid, tr=0, pr=0),
              5: start(1, rate=mid, tr=0, pr=0), 11: ("stop",)}}),
    ("d1 a deferred start after a select on a running timer", [fall, short], {
        "A": {0: start(1), 2: retune(64, 200), 4: start(2, deferred=1), 11: ("stop",)}}),
    ("d2 a deferred start after the gap", [fall, short], {
        "A": {0: start(1), 2: start(1, rate=(64, 200), tr=0, pr=0), 4: start(2, deferred=1),
              11: ("stop",)}}),
    ("d3 a deferred start after a stop and a select", [fall, short], {
        "A": {0: start(1), 2: ("stop",), 3: retune(100, 200), 5: start(2, deferred=1),
              11: ("stop",)}}),
    ("d4 a deferred start after a count on a running timer", [fall, short], {
        "A": {0: start(1), 2: retune(200, 100), 4: start(2, deferred=1), 11: ("stop",)}}),
    ("e1 a select on a source with a marker before its last row", [fall], {
        "A": {0: start(1), 2: retune(64, 200), 10: ("stop",)}}),
    ("e2 a select after the halt at a marker before the last row", [fall], {
        "A": {0: start(1, rate=(64, 200)), 6: retune(64, 100), 10: ("stop",)}}),
    ("e3 the gap past a marker before the last row", [fall, short], {
        "A": {0: start(2, rate=(64, 200)), 2: start(1, rate=(64, 200), tr=0, pr=0),
              10: ("stop",)}}),
    ("e4 the gap before a marker before the last row", [fall, short], {
        "A": {0: start(2, rate=(64, 200)), 1: start(1, rate=(64, 200), tr=0, pr=0),
              10: ("stop",)}}),
]
# the row of the fall whose marker e1 to e3 set, before its last
MARKED = 5
if wanted:
    cases = [c for c in cases if c[0].split()[0] in wanted]
for title, sources, timers, *more in cases:
    tune = t.effects_tune(title, 12, sources, timers, cuts=True)
    at, version = t.built(title.split()[0], tune, checked=False)
    to = os.path.join(W, 'tunes', '' if title[0] == 'n' else 'step4',
                      title.split()[0] + '.ymxr')
    shutil.copy(at, to)
    if title[0] == 'e':
        # the fall's rows, 15 down to 1 and the marked 0, in the file once;
        # bit 7 of row MARKED set
        data = bytearray(open(to, 'rb').read())
        rows = bytes(range(15, 0, -1)) + b'\x80'
        found = data.find(rows)
        assert found > 0 and data.find(rows, found + 1) < 0, title
        data[found + MARKED] |= 0x80
        open(to, 'wb').write(data)
    shutil.rmtree(os.path.dirname(at), ignore_errors=True)
    print(title, version)
