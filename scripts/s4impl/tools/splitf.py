"""-split's frames without code and without a register write of the
tunes named, each with its index and what the plain call wrote:
python3 splitf.py -split [-map] [-abs] tunes..."""
import sys, os, tempfile
D = '/private/tmp/claude-504/s/030295990810/scratchpad/s4impl'
TREE = os.environ.get('TREE', os.path.expanduser('~/git/YMXR-473'))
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
    work = tempfile.mkdtemp(prefix="splitf")
    for path in names:
        pair = t.buffered_pair(path, work, plain, buffered, 1)
        if isinstance(pair, str):
            print(path, pair); continue
        _, one, other = pair
        watch = t.Advances(other, buffered[1])
        counters = (t.CyclesOn(test_dtx), t.CyclesOn(test_dtx))
        counters[0].attach(one); counters[1].attach(other)
        def spent(c, m, call):
            c._settle(None); before = c.cycles
            d0 = m.call(call, a0=t.BUFFERED_WS); c._settle(None)
            return d0, c.cycles - before
        empty = buffered[1]["BS_CODE"] + 2
        out = []
        for f in range(int(os.environ.get('FR', '300'))):
            watch.largest = 0
            _, a = spent(counters[1], other, "advance")
            d0, p = spent(counters[0], one, "play")
            _, b = spent(counters[1], other, "play")
            if d0 == 0xFFFFFFFF: break
            if watch.largest == empty and not one.psg:
                out.append((a + b - p, f, a, b, p, len(one.mfp)))
        out.sort()
        print(os.path.basename(path), "fixed", len(out), "least", out[:6], "most", out[-3:])
    return "done"
t.split_runs = mine
t.main()
