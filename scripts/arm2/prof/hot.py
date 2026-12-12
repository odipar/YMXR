# The -split frames with the most cycles of the advance and the play call
# together, as -split's bound reads them, with the cycles and the entries
# of each routine. TUNES (names as -map selects them), FLAGS (default
# -map), G (default 0), TOP, FRAMES and TREE. Run by hot.sh.
import sys, os, tempfile
G = int(os.environ.get("G", "0"))
TUNES = os.environ["TUNES"].split()
sys.argv = ["x"] + os.environ.get("FLAGS", "-map").split() + ["-split"] + (
    ["-near%d" % G] if G else []) + (["-frames%s" % os.environ["FRAMES"]] if "FRAMES" in os.environ else []) + TUNES
TREE = os.environ.get("TREE", "/Users/rapido/git/YMXR-473-work/arm2/tree")
sys.path.insert(0, os.path.join(TREE, "68k", "test", "emu"))
import test_ymxr as T
sys.path.insert(0, os.path.join(os.path.expanduser("~/git/DTX"), "68k", "test", "emu"))
import test_dtx
T.with_movep(test_dtx)
TOP = int(os.environ.get("TOP", "3"))
SHOW = int(os.environ.get("SHOW", "18"))


def one_run(path, plain, buffered):
    work = tempfile.mkdtemp(prefix="hot", dir=os.environ.get("TMPDIR"))
    pair = T.buffered_pair(path, work, plain, buffered, 1)
    if isinstance(pair, str):
        return pair
    _, one, other = pair
    s = other.symbols
    names = sorted((a, n) for n, a in s.items() if n in s.text and "." not in n)
    regions = {}
    for (a, n), (b, _) in zip(names, names[1:]):
        if b > a:
            regions[n] = (T.CODE + a, T.CODE + b)
    heads = [low for low, _ in regions.values()]
    c0, c1 = T.CyclesOn(test_dtx), T.CyclesOn(test_dtx)
    c0.attach(one)
    c1.attach(other, regions=regions, heads=heads)
    byhead = {low: n for n, (low, _) in regions.items()}

    def spent(c, m, call):
        c._settle(None)
        before = c.cycles
        sp = dict(c.spent) if c is c1 else None
        hp = dict(c.hits) if c is c1 else None
        d0 = m.call(call, a0=T.BUFFERED_WS)
        c._settle(None)
        if sp is None:
            return d0, c.cycles - before, None
        d = {k: (c.spent[k] - sp[k], c.hits.get(regions[k][0], 0) - hp.get(regions[k][0], 0))
             for k in c.spent if c.spent[k] != sp[k]}
        return d0, c.cycles - before, d
    rows = []
    traces = set(int(x) for x in os.environ.get("TRACE", "-1").split(",") if x)
    trace = max(traces)
    order = []
    inner = c1.counter._settle
    lows = sorted((low, high, n) for n, (low, high) in regions.items())
    import bisect
    starts = [l for l, _, _ in lows]

    def traced(next_pc):
        pending = c1.counter.pending
        before = c1.counter.cycles
        inner(next_pc)
        if pending is None or not order or order[0] != "on":
            return
        k = bisect.bisect_right(starts, pending[0]) - 1
        name = lows[k][2] if k >= 0 and pending[0] < lows[k][1] else "?"
        cyc = c1.counter.cycles - before
        if len(order) > 1 and order[-1][0] == name:
            order[-1][1] += cyc
        else:
            order.append([name, cyc])
    if trace >= 0:
        c1.counter._settle = traced
    for i in range(T.buffered_frames()):
        if i in traces:
            order[:] = ["on"]
        _, a, da = spent(c1, other, "advance")
        if i in traces:
            print("trace of advance %d:" % i)
            print(" ".join("%s:%d" % (n[5:] if n.startswith("ymxr_") else n, c) for n, c in order[1:]))
            order[:] = []
        d0, p, _ = spent(c0, one, "play")
        _, b, db = spent(c1, other, "play")
        if d0 == 0xFFFFFFFF:
            break
        rows.append((a, b, p, da, db))
    return rows


def show(title, d):
    top = sorted(d.items(), key=lambda x: -x[1][0])[:SHOW]
    print("      %s: %s" % (title, ", ".join(
        "%s %d/%d" % (k[5:] if k.startswith("ymxr_") else k, v, n) for k, (v, n) in top)))


def run(names):
    plain, buffered = T.buffered_builds()
    for path in names:
        rows = one_run(path, plain, buffered)
        if isinstance(rows, str):
            print(os.path.basename(path), "left out:", rows)
            continue
        n = len(rows)
        both = [r[0] + r[1] for r in rows]
        plays = max(r[2] for r in rows)
        avg = sum(both) / n - sum(r[2] for r in rows) / n
        print("%s G %d: %d frames, over at most %d (the plain call at most %d, bound %.0f),"
              " over on average %.0f (bound %.0f)" % (
                  os.path.basename(path), G, n, max(both) - plays, plays, 398 + 0.4 * plays,
                  avg, 398 + 0.25 * sum(r[2] for r in rows) / n))
        if "RANGE" in os.environ:
            lo, hi = map(int, os.environ["RANGE"].split("-"))
            for i in range(lo, min(hi + 1, n)):
                m = sum(v for k, (v, _) in rows[i][3].items() if k.startswith("ymxr_m"))
                print("  frame %d: advance and play %d, over %d (advance %d, play %d, plain %d;"
                      " ymxr_m* %d)" % (i, both[i], both[i] - plays, rows[i][0], rows[i][1],
                                        rows[i][2], m))
        if "SUM" in os.environ:
            tot = {}
            for r in rows:
                for k, (v, c) in r[3].items():
                    a = tot.setdefault(k, [0, 0])
                    a[0] += v
                    a[1] += c
            print("  advance totals over %d frames, cycles/entries: %s" % (n, ", ".join(
                "%s %d/%d" % (k, v, c) for k, (v, c) in sorted(
                    tot.items(), key=lambda t: -t[1][0])[:int(os.environ["SUM"])])))
        for i in sorted(range(n), key=lambda i: -both[i])[:TOP]:
            print("  frame %d: advance and play %d (advance %d, play %d, plain %d)" % (
                i, both[i], rows[i][0], rows[i][1], rows[i][2]))
            show("advance, cycles/entries", rows[i][3])
            show("play", rows[i][4])
    return "done"


T.split_runs = run
T.main()
