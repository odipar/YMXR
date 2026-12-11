"""bcost.py -split [-map] [-abs] TUNE...: per tune, the advance's cycles
over every frame (sum, average, most) and the cycles of ymxr_bres (with
ymxr_bresd), ymxr_mfq, ymxr_mtimes and ymxr_xrows summed over the frames,
with the frames ymxr_bres runs in; FR (env) prints those frames' figures."""
import sys, os, tempfile, collections
M = '/private/tmp/claude-504/s/030295990810/scratchpad/rapm'
TREE = os.environ['TREE']
os.environ['TMPDIR'] = M + '/tmp'
tempfile.tempdir = M + '/tmp'
os.environ['DTX_REPO'] = os.path.expanduser('~/git/DTX')
os.environ['DTX_WRITE'] = os.path.expanduser('~/git/DTX/bin/dtx-write')
sys.path.insert(0, TREE + '/68k/test/emu')
os.chdir(TREE + '/68k/test/emu')
import test_ymxr as t
t.DTX_WRITE = os.environ['DTX_WRITE']
KEYS = [('bres', ('ymxr_bres', 'ymxr_bresd')), ('mfq', ('ymxr_mfq',)),
        ('mtimes', ('ymxr_mtimes',)), ('xrows', ('ymxr_xrows', 'ymxr_xcut'))]

def mine(names):
    sys.path.insert(0, os.path.join(t.DTX_REPO, "68k", "test", "emu"))
    import test_dtx
    t.with_movep(test_dtx)
    plain, buffered = t.buffered_builds()
    work = tempfile.mkdtemp(prefix="bcost")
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
        for f in range(int(os.environ.get('NF', '1000'))):
            _, a, pa = spent(counters[1], other, "advance")
            d0, p, _ = spent(counters[0], one, "play")
            _, b, pb = spent(counters[1], other, "play")
            if d0 == 0xFFFFFFFF: break
            rows.append((f, a, pa))
        n = len(rows)
        tot = collections.Counter()
        most = 0; runs = 0
        for f, a, pa in rows:
            for key, labs in KEYS:
                tot[key] += sum(pa.get(l, 0) for l in labs)
            b = pa.get('ymxr_bres', 0) + pa.get('ymxr_bresd', 0)
            if b:
                runs += 1; most = max(most, b)
        print("%-14s %4d frames adv sum %8d avg %6.0f most %6d | bres %7d in %3d frames, most %5d | mfq %6d mtimes %6d xrows %6d"
              % (os.path.basename(path), n, sum(r[1] for r in rows), sum(r[1] for r in rows) / n,
                 max(r[1] for r in rows), tot['bres'], runs, most, tot['mfq'], tot['mtimes'], tot['xrows']))
        for x in os.environ.get('FR', '').split(','):
            if x:
                f, a, pa = rows[int(x)]
                print("   frame %d adv %d: %s" % (f, a, ' '.join('%s %d' % (k, sum(pa.get(l, 0) for l in labs)) for k, labs in KEYS)))
    return "done"
t.split_runs = mine
t.main()
