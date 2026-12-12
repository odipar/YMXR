# The cycles of each instruction of the advance, the play call and the
# plain play call on frames without code and without a register write, as
# -split counts F: TUNE (a path, or "reference" for split_reference's
# tune), FLAGS (default none), TREE, FRAME (the n-th such frame, default
# 0), FRAMES (default 200). Each instruction of the core is printed with
# its symbol and offset and its cycles; the cycles outside the core (the
# image, DTX's advance) are summed on one line. Run by fpath.sh.
import sys, os, tempfile, bisect
FLAGS = os.environ.get("FLAGS", "").split()
TUNE = os.environ["TUNE"]
sys.argv = ["x"] + FLAGS + ["-split"] + ([] if TUNE == "reference" else [TUNE])
TREE = os.environ.get("TREE", "/Users/rapido/git/YMXR-473-work/f1/tree")
sys.path.insert(0, os.path.join(TREE, "68k", "test", "emu"))
import test_ymxr as T
sys.path.insert(0, os.path.join(os.path.expanduser("~/git/DTX"), "68k", "test", "emu"))
import test_dtx
T.with_movep(test_dtx)
WANT = int(os.environ.get("FRAME", "0"))
NFR = int(os.environ.get("FRAMES", "200"))


def labels(symbols, size):
    names = sorted((a, n) for n, a in symbols.items()
                   if n in symbols.text and 0 <= a < size)
    return [a for a, _ in names], [n for _, n in names]


def where(starts, names, pc):
    off = pc - T.CODE
    k = bisect.bisect_right(starts, off) - 1
    if k < 0 or off < 0 or off >= starts[-1] + 4096:
        return None
    return "%s+%d" % (names[k], off - starts[k])


def run(names):
    plain, buffered = T.buffered_builds()
    tune = names[0] if TUNE != "reference" else T.split_reference()
    work = tempfile.mkdtemp(prefix="fpath", dir=os.environ.get("TMPDIR"))
    pair = T.buffered_pair(tune, work, plain, buffered, 1)
    assert not isinstance(pair, str), pair
    _, one, other = pair
    watch = T.Advances(other, other.symbols)
    sizes = (len(one.code), len(other.code))
    marks = (labels(one.symbols, sizes[0]), labels(other.symbols, sizes[1]))
    traces = ([], [])
    on = [False]
    counters = (T.CyclesOn(test_dtx), T.CyclesOn(test_dtx))
    for i, (c, m) in enumerate(zip(counters, (one, other))):
        c.attach(m)
        inner = c.counter._settle

        def traced(next_pc, inner=inner, c=c, i=i):
            pending = c.counter.pending
            before = c.counter.cycles
            inner(next_pc)
            if pending is not None and on[0]:
                traces[i].append((pending[0], c.counter.cycles - before))
        c.counter._settle = traced
    patched = []
    one.mu.hook_add(T.UC_HOOK_MEM_WRITE, lambda *a: patched.append(a[2]), begin=0, end=0xFFF)
    one.mu.hook_add(T.UC_HOOK_MEM_WRITE, lambda *a: patched.append(a[2]),
                    begin=T.CODE, end=T.CODE + sizes[0] - 1)
    empty = other.symbols["BS_CODE"] + 2

    def spent(c, m, call):
        c._settle(None)
        before = c.cycles
        d0 = m.call(call, a0=T.BUFFERED_WS)
        c._settle(None)
        return d0, c.cycles - before
    seen = 0
    for frame in range(NFR):
        watch.largest = 0
        for t in traces:
            t.clear()
        on[0] = True
        _, a = spent(counters[1], other, "advance")
        adv = list(traces[1])
        traces[1].clear()
        patched.clear()
        d0, p = spent(counters[0], one, "play")
        _, b = spent(counters[1], other, "play")
        on[0] = False
        if d0 == 0xFFFFFFFF:
            break
        if not (watch.largest == empty and not (one.psg or one.mfp or patched)):
            continue
        if seen < WANT:
            seen += 1
            continue
        print("frame %d: advance %d, play %d, plain %d, F-frame %d" % (frame, a, b, p, a + b - p))
        for title, trace, k in (("advance", adv, 1), ("play", traces[1], 1),
                                ("plain play", traces[0], 0)):
            starts, names = marks[k]
            outside = 0
            total = 0
            print("== %s" % title)
            for pc, cyc in trace:
                total += cyc
                w = where(starts, names, pc) if pc - T.CODE < sizes[k] else None
                if w is None:
                    outside += cyc
                    continue
                print("  %06x %-40s %4d" % (pc - T.CODE, w, cyc))
            print("  outside the core: %d; total %d" % (outside, total))
        return "done"
    return "no such frame"


T.split_runs = run
T.main()
