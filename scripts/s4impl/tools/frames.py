"""-split's cycles frame by frame of one tune, the worktree's buffered core
and a585798's side by side: python3 frames.py -split -map [-abs] TUNE"""
import sys, os, tempfile
D = '/private/tmp/claude-504/s/030295990810/scratchpad/s4impl'
TREE = os.path.expanduser('~/git/YMXR-473')
os.environ['TMPDIR'] = D + '/tmp'
tempfile.tempdir = D + '/tmp'
os.environ['DTX_REPO'] = os.path.expanduser('~/git/DTX')
os.environ['DTX_WRITE'] = os.path.expanduser('~/git/DTX/bin/dtx-write')
sys.path.insert(0, TREE + '/68k/test/emu')
os.chdir(TREE + '/68k/test/emu')
import test_ymxr as t
t.DTX_WRITE = os.environ['DTX_WRITE']
original = t.assemble

def runs(path, base):
    def asm(source, defines, sources=None):
        if base and t.BUF_ON in defines:
            sources = D + '/tmp/base/68k'
        return original(source, defines, sources)
    t.assemble = asm
    t._BUILT.clear()
    sys.path.insert(0, os.path.join(t.DTX_REPO, "68k", "test", "emu"))
    import test_dtx
    t.with_movep(test_dtx)
    plain, buffered = t.buffered_builds()
    work = tempfile.mkdtemp(prefix="frames")
    _, one, other = t.buffered_pair(path, work, plain, buffered, 1)
    counters = (t.CyclesOn(test_dtx), t.CyclesOn(test_dtx))
    counters[0].attach(one); counters[1].attach(other)
    def spent(c, m, call):
        c._settle(None); before = c.cycles
        d0 = m.call(call, a0=t.BUFFERED_WS); c._settle(None)
        return d0, c.cycles - before
    out = []
    for f in range(int(os.environ.get('FR', '24'))):
        _, a = spent(counters[1], other, "advance")
        d0, p = spent(counters[0], one, "play")
        _, b = spent(counters[1], other, "play")
        out.append((a, b, p))
    return out

def mine(names):
    for path in names:
        new, old = runs(path, False), runs(path, True)
        print(os.path.basename(path), "frame: advance play plain over | a585798's")
        for f, (n, o) in enumerate(zip(new, old)):
            print("%3d: %5d %5d %5d %6d | %5d %5d %5d %6d" % (
                f, *n, n[0] + n[1] - n[2], *o, o[0] + o[1] - o[2]))
        print("average over: %.0f against %.0f" % (
            sum(a + b - p for a, b, p in new) / len(new), sum(a + b - p for a, b, p in old) / len(old)))
    return "done"
t.split_runs = mine
t.main()
