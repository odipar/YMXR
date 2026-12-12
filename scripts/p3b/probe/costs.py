"""The advance's cycles of each frame under -map -split, not part of the
rig: costs.py TREE TUNE FRAMES, a line a frame: the frame, the plain
call, the advance and the play call."""
import sys, os, tempfile
W = '/Users/rapido/git/YMXR-473-work/p3b'
os.environ['TMPDIR'] = W + '/tmp'
tempfile.tempdir = W + '/tmp'
os.environ['DTX_REPO'] = os.path.expanduser('~/git/DTX')
os.environ['DTX_WRITE'] = os.path.expanduser('~/git/DTX/bin/dtx-write')
tree, tune, frames = sys.argv[1], sys.argv[2], int(sys.argv[3])
sys.argv = ['x', '-map', '-split', '-frames%d' % frames]
sys.path.insert(0, tree + '/68k/test/emu')
import test_ymxr as t
sys.path.insert(0, os.path.join(t.DTX_REPO, "68k", "test", "emu"))
import test_dtx
t.with_movep(test_dtx)
t.DEFINES[:] = [t.MAP_ON]
plain, buffered = t.buffered_builds()
work = tempfile.mkdtemp(prefix='costs')
plays, advances, rings, fixed, tested = t.split_tune(tune, work, plain, buffered, test_dtx)
for f, (p, a, b) in enumerate(zip(plays, advances, rings)):
    print(f, p, a, b)
