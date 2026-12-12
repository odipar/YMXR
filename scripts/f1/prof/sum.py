# Over FRAMES frames (default 3000) of each tune named, as -split runs
# them: the cycles of the advance, the play call and the plain play call
# summed by routine (the core's symbols, the code of the slot as "slot",
# the image and DTX's advance as "outside"), and the chip writes of the
# plain call a frame on average. TUNES, FLAGS, TOP and TREE. Run by
# sum.sh.
import sys, os, tempfile, bisect
FLAGS = os.environ.get("FLAGS", "").split()
TUNES = os.environ["TUNES"].split("|")
sys.argv = ["x"] + FLAGS + ["-split"] + TUNES
TREE = os.environ.get("TREE", "/Users/rapido/git/YMXR-473-work/f1/tree")
sys.path.insert(0, os.path.join(TREE, "68k", "test", "emu"))
import test_ymxr as T
sys.path.insert(0, os.path.join(os.path.expanduser("~/git/DTX"), "68k", "test", "emu"))
import test_dtx
T.with_movep(test_dtx)
NFR = int(os.environ.get("FRAMES", "3000"))
TOP = int(os.environ.get("TOP", "25"))


def labels(symbols, size):
    names = sorted((a, n) for n, a in symbols.items()
                   if n in symbols.text and 0 <= a < size and "." not in n)
    return [a for a, _ in names], [n for _, n in names]


def one(path, plain, buffered):
    work = tempfile.mkdtemp(prefix="fsum", dir=os.environ.get("TMPDIR"))
    pair = T.buffered_pair(path, work, plain, buffered, 1)
    if isinstance(pair, str):
        return pair
    _, a, b = pair
    sizes = (len(a.code), len(b.code))
    marks = (labels(a.symbols, sizes[0]), labels(b.symbols, sizes[1]))
    ring = (T.BUFFERED_RING, T.BUFFERED_RING + 0x10000)
    sums = ({}, {}, {})
    where = [0]
    counters = (T.CyclesOn(test_dtx), T.CyclesOn(test_dtx))
    for i, (c, m) in enumerate(zip(counters, (a, b))):
        c.attach(m)
        inner = c.counter._settle
        starts, names = marks[i]

        def traced(next_pc, inner=inner, c=c, starts=starts, names=names, size=sizes[i]):
            pending = c.counter.pending
            before = c.counter.cycles
            inner(next_pc)
            if pending is None:
                return
            pc = pending[0]
            off = pc - T.CODE
            if 0 <= off < size:
                k = bisect.bisect_right(starts, off) - 1
                name = names[k] if k >= 0 else "?"
            elif ring[0] <= pc < ring[1]:
                name = "slot"
            else:
                name = "outside"
            d = sums[where[0]]
            d[name] = d.get(name, 0) + c.counter.cycles - before
        c.counter._settle = traced

    def spent(c, m, call, w):
        c._settle(None)
        where[0] = w
        d0 = m.call(call, a0=T.BUFFERED_WS)
        c._settle(None)
        return d0
    n, writes = 0, 0
    for _ in range(min(NFR, T.buffered_frames())):
        spent(counters[1], b, "advance", 1)
        d0 = spent(counters[0], a, "play", 0)
        writes += len(a.psg)
        spent(counters[1], b, "play", 2)
        if d0 == 0xFFFFFFFF:
            break
        n += 1
    return n, writes, sums


def run(names):
    plain, buffered = T.buffered_builds()
    for path in names:
        r = one(path, plain, buffered)
        if isinstance(r, str):
            print(os.path.basename(path), "left out:", r)
            continue
        n, writes, (p, adv, play) = r
        tp, ta, tb = sum(p.values()) / n, sum(adv.values()) / n, sum(play.values()) / n
        print("%s: %d frames, chip writes %.2f a frame; plain %.0f, advance %.0f, play %.0f,"
              " over %.0f" % (os.path.basename(path), n, writes / n, tp, ta, tb, ta + tb - tp))
        keys = set(p) | set(adv) | set(play)
        rows = sorted(keys, key=lambda k: -abs(adv.get(k, 0) + play.get(k, 0) - p.get(k, 0)))
        for k in rows[:TOP]:
            print("  %-28s plain %8.1f advance %8.1f play %8.1f  over %8.1f" % (
                k, p.get(k, 0) / n, adv.get(k, 0) / n, play.get(k, 0) / n,
                (adv.get(k, 0) + play.get(k, 0) - p.get(k, 0)) / n))
    return "done"


T.split_runs = run
T.main()
