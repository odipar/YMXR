"""-split's cycles frame by frame of one tune on the worktree's cores, with
each effect's control column: python3 fr4.py -split [-map] [-abs] TUNE"""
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

def mine(names):
    sys.path.insert(0, os.path.join(t.DTX_REPO, "68k", "test", "emu"))
    import test_dtx
    t.with_movep(test_dtx)
    plain, buffered = t.buffered_builds()
    work = tempfile.mkdtemp(prefix="frames")
    for path in names:
        tune, one, other = t.buffered_pair(path, work, plain, buffered, 1)
        counters = (t.CyclesOn(test_dtx), t.CyclesOn(test_dtx))
        counters[0].attach(one); counters[1].attach(other)
        def spent(c, m, call):
            c._settle(None); before = c.cycles
            m.call(call, a0=t.BUFFERED_WS); c._settle(None)
            return c.cycles - before
        tot = 0
        n = int(os.environ.get('FR', '40'))
        for f in range(n):
            a = spent(counters[1], other, "advance")
            p = spent(counters[0], one, "play")
            b = spent(counters[1], other, "play")
            row = tune.rows[(f + 1) % tune.R] if f + 1 < tune.R else None
            cols = " ".join("%02X" % row[t.EFFECT + 4 * e + 2] for e in range(4)) if row else ""
            tot += a + b - p
            print("%3d: adv %5d play %5d plain %5d over %6d | row %d %s" % (f, a, b, p, a + b - p, f + 1, cols))
        print("average over %.0f" % (tot / n))
    return "done"
t.split_runs = mine
t.main()
