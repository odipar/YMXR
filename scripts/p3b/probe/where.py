"""The instructions of the advance in one frame under -map -split, by the
label before each, not part of the rig: where.py TREE TUNE FRAME [defer]."""
import sys, os, tempfile, bisect, collections
W = '/Users/rapido/git/YMXR-473-work/p3b'
os.environ['TMPDIR'] = W + '/tmp'
tempfile.tempdir = W + '/tmp'
os.environ['DTX_REPO'] = os.path.expanduser('~/git/DTX')
os.environ['DTX_WRITE'] = os.path.expanduser('~/git/DTX/bin/dtx-write')
tree, tune, frame = sys.argv[1], sys.argv[2], int(sys.argv[3])
defer = len(sys.argv) > 4
sys.argv = ['x', '-map', '-split', '-frames%d' % (frame + 1)] + (['-defer'] if defer else [])
sys.path.insert(0, tree + '/68k/test/emu')
import test_ymxr as t
sys.path.insert(0, os.path.join(t.DTX_REPO, "68k", "test", "emu"))
import test_dtx
t.with_movep(test_dtx)
t.DEFINES[:] = [t.MAP_ON] + ([t.DEFER_ON] if defer else [])
plain, buffered = t.buffered_builds()
work = tempfile.mkdtemp(prefix='where')
pair = t.buffered_pair(tune, work, plain, buffered, 1)
_, one, other = pair
sy = other.symbols
labels = sorted((v, k) for k, v in sy.items() if k.startswith('ymxr_') and isinstance(v, int)
                and 0 <= v < len(other.code))
addrs = [v for v, k in labels]
counts = collections.Counter()
on = [False]
def hook(mu, address, size, data):
    if on[0]:
        i = bisect.bisect_right(addrs, address - t.CODE) - 1
        counts[labels[i][1] if i >= 0 else '?'] += 1
other.mu.hook_add(t.UC_HOOK_CODE, hook, begin=t.CODE, end=t.CODE + len(other.code))
for f in range(frame + 1):
    on[0] = f == frame
    other.call('advance', a0=t.BUFFERED_WS)
    one.call('play', a0=t.BUFFERED_WS)
    on[0] = False
    other.call('play', a0=t.BUFFERED_WS)
for k, v in sorted(counts.items()):
    print(k, v)
