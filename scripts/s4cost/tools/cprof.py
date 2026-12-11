"""cprof.py -split [-map] [-abs] TUNE: the cycles of each frame of -split
(advance, play, plain, over), and for the frames TOP (env, default 4)
whose over is largest, or the frames FR (env, comma-separated), the
advance's cycles per routine (from each ymxr_ label to the next)."""
import sys, os, tempfile, bisect, collections
C = '/private/tmp/claude-504/s/030295990810/scratchpad/s4cost'
TREE = os.environ.get('TREE', C + '/tree')
os.environ['TMPDIR'] = C + '/tmp'
tempfile.tempdir = C + '/tmp'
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
    work = tempfile.mkdtemp(prefix="cprof")
    for path in names:
        pair = t.buffered_pair(path, work, plain, buffered, 1)
        if isinstance(pair, str):
            print(path, pair); continue
        _, one, other = pair
        syms = other.symbols
        labs = sorted((v, k) for k, v in syms.items() if isinstance(v, int) and k.startswith('ymxr_')
                      and 0 < v < len(other.code))
        regions = {}
        for i, (v, k) in enumerate(labs):
            end = labs[i + 1][0] if i + 1 < len(labs) else len(other.code)
            if end > v:
                regions[k] = (t.CODE + v, t.CODE + end)
        counters = (t.CyclesOn(test_dtx), t.CyclesOn(test_dtx))
        counters[0].attach(one)
        counters[1].attach(other, regions=regions)
        def spent(c, m, call):
            c._settle(None); before = c.cycles
            snap = dict(c.spent)
            d0 = m.call(call, a0=t.BUFFERED_WS); c._settle(None)
            per = {k: c.spent[k] - snap.get(k, 0) for k in c.spent if c.spent[k] - snap.get(k, 0)}
            return d0, c.cycles - before, per
        rows = []
        for f in range(int(os.environ.get('NF', '300'))):
            _, a, pa = spent(counters[1], other, "advance")
            d0, p, _ = spent(counters[0], one, "play")
            _, b, pb = spent(counters[1], other, "play")
            if d0 == 0xFFFFFFFF: break
            rows.append((f, a, b, p, a + b - p, pa, pb))
        n = len(rows)
        print("%s: %d frames, plain avg %.0f most %d, both avg %.0f most %d, over avg %.0f, at most %d"
              % (os.path.basename(path), n, sum(r[3] for r in rows) / n, max(r[3] for r in rows),
                 sum(r[1] + r[2] for r in rows) / n, max(r[1] + r[2] for r in rows),
                 sum(r[4] for r in rows) / n,
                 max(r[1] + r[2] for r in rows) - max(r[3] for r in rows)))
        if os.environ.get('ALL'):
            for r in rows:
                print("  f%-4d adv %5d play %4d plain %5d over %5d" % r[:5])
        if os.environ.get('FR'):
            pick = [rows[int(x)] for x in os.environ['FR'].split(',')]
        else:
            pick = sorted(rows, key=lambda r: -r[4])[:int(os.environ.get('TOP', '4'))]
        for r in pick:
            print("  frame %d: adv %d play %d plain %d over %d" % r[:5])
            for k, v in sorted(r[5].items(), key=lambda kv: -kv[1])[:int(os.environ.get('NR', '18'))]:
                print("     %6d %s" % (v, k))
    return "done"
t.split_runs = mine
t.main()
