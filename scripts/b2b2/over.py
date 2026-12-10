# The cost over the plain call a frame, advance and play call together,
# of each frame of the named tunes past F + 200 cycles: over.py [-abs] tune...
import sys, os
argv = sys.argv[1:]
names = [a for a in argv if not a.startswith('-')]
frames = next((int(a[7:]) for a in argv if a.startswith('-frames')), 60)
sys.argv = ['test_ymxr.py', '-map']
sys.path.insert(0, '/Users/rapido/git/YMXR-473/68k/test/emu')
import test_ymxr as t
t.MAP = True
t.PCREL = '-abs' not in argv
t.MOST_FRAMES = frames
t.DEFINES[:] = [t.MAP_ON] + (['-dYMXR_PCREL=0'] if not t.PCREL else [])
sys.path.insert(0, os.path.join(t.DTX_REPO, "68k", "test", "emu"))
import test_dtx
t.with_movep(test_dtx)
plain, buffered = t.buffered_builds()
work = os.environ["TMPDIR"]
for path in t.buffered_names(names, None):
    plays, advances, rings, fixed = t.split_tune(path, work, plain, buffered, test_dtx)
    f = min(fixed) if fixed else 366
    print(os.path.basename(path), "F", f)
    for k, (p, a, b) in enumerate(zip(plays, advances, rings)):
        if a + b - p > f + 200:
            print("  frame %3d plain %5d adv %5d play %5d over %5d (F + %d, %.0f%%)" % (k, p, a, b, a + b - p, a + b - p - f, 100.0 * (a + b - p - f) / p))
