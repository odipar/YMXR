"""prof.py TUNE FRAME: instructions per routine in the buffered core's
advance of frame FRAME (-split's order, the advance one frame ahead)."""
import sys, os, tempfile, bisect, collections
D = '/private/tmp/claude-504/s/030295990810/scratchpad/s4impl'
TREE = os.path.expanduser('~/git/YMXR-473')
os.environ['TMPDIR'] = D + '/tmp'
tempfile.tempdir = D + '/tmp'
os.environ['DTX_REPO'] = os.path.expanduser('~/git/DTX')
os.environ['DTX_WRITE'] = os.path.expanduser('~/git/DTX/bin/dtx-write')
sys.path.insert(0, TREE + '/68k/test/emu')
os.chdir(TREE + '/68k/test/emu')
path, at = sys.argv[1], int(sys.argv[2])
sys.argv = ['x'] + sys.argv[3:]
import test_ymxr as t
from unicorn import UC_HOOK_CODE
t.DTX_WRITE = os.environ['DTX_WRITE']
plain, buffered = t.buffered_builds()
work = tempfile.mkdtemp(prefix="prof")
tune, one, other = t.buffered_pair(path, work, plain, buffered, 1)
syms = other.symbols
rev = sorted((v, k) for k, v in syms.items() if isinstance(v, int) and k.startswith('ymxr_')
             and 0 < v < len(other.code))
keys = [v for v, _ in rev]
count = collections.Counter()
on = [False]
def code(mu, addr, size, data):
    if on[0]:
        i = bisect.bisect_right(keys, addr - t.CODE) - 1
        count[rev[i][1] if i >= 0 else '?'] += 1
other.mu.hook_add(UC_HOOK_CODE, code, begin=t.CODE, end=t.CODE + len(other.code))
for f in range(at + 1):
    on[0] = f == at
    other.call("advance", a0=t.BUFFERED_WS)
    on[0] = False
    one.call("play", a0=t.BUFFERED_WS)
    other.call("play", a0=t.BUFFERED_WS)
for k, v in count.most_common(25):
    print("%6d %s" % (v, k))
print(sum(count.values()))
