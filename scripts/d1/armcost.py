# The cycles of each advance and play call at G 0 and at G (#473,
# decision 1), the ticks at the timers' times: the frames whose advance
# runs ymxr_bnarm, and the frames whose play call has a test or the
# count's test of an arming. Run by armcost.sh.
import sys, os, tempfile, struct
from collections import Counter
G = int(os.environ.get("G", "8192"))
TUNES = os.environ["TUNES"].split()
sys.argv = ["x"] + os.environ.get("FLAGS", "").split() + ["-ticked"] + (
    [] if os.environ.get("ZERO") else ["-near%d" % G]) + TUNES
TREE = os.environ.get("TREE", os.path.expanduser("~/git/YMXR-473"))
sys.path.insert(0, os.path.join(TREE, "68k", "test", "emu"))
import test_ymxr as T
sys.path.insert(0, os.path.join(os.path.expanduser("~/git/DTX"), "68k", "test", "emu"))
import test_dtx
T.with_movep(test_dtx)
FRAMES = int(os.environ.get("FRAMES", "400"))


def one_run(path, plain, buffered, g):
    if hasattr(T, "NEAR"):
        T.NEAR = (g, "", "") if g else None
    work = tempfile.mkdtemp(prefix="armcost", dir=os.environ.get("TMPDIR"))
    tune, one, other = T.buffered_pair(path, work, plain, buffered, T.BUFFERED_AHEAD)
    s = other.symbols
    c = T.CyclesOn(test_dtx)
    c.attach(other)
    counter = c.counter
    marks = Counter()
    for label in ("ymxr_bnarm", "ymxr_ptailn", "ymxr_ptail", "ymxr_pnhalt",
                  "ymxr_pnswitch", "ymxr_bnmove", "ymxr_pstart"):
        if label in s:
            at = T.CODE + s[label]
            def h(mu, address, size, data, label=label):
                marks[label] += 1
            other.mu.hook_add(T.UC_HOOK_CODE, h, begin=at, end=at)
    watch = T.Advances(other, s)
    timers = T.Timers.of_machine(one, tune.effects, None)
    one.timers = other.timers = timers
    timers.apply(one.mfp)
    clocks = T.host_length(tune.rate) / 65536.0
    rows = []
    while True:
        b = counter.cycles
        marks.clear()
        more = watch.advance("x")
        rows.append(("advance", counter.cycles - b, dict(marks)))
        if not more:
            break
    for f in range(FRAMES):
        b = counter.cycles
        marks.clear()
        watch.advance("x")
        rows.append(("advance", counter.cycles - b, dict(marks)))
        b = counter.cycles
        marks.clear()
        one.call("play", a0=T.BUFFERED_WS)
        other.call("play", a0=T.BUFFERED_WS)
        rows.append(("play", counter.cycles - b, dict(marks)))
        timers.apply(one.mfp)
        for i in timers.due(clocks):
            one.interrupt(T.TIMER[i]["vector"])
            other.interrupt(T.TIMER[i]["vector"])
            timers.apply(one.mfp)
    return rows


def totals(names):
    """With ZERO set: the cycles of the advances and of the play calls at
    G 0, summed over each tune, for a compare of two trees."""
    plain, buffered = T.buffered_builds()
    for path in names:
        rows = one_run(path, plain, buffered, 0)
        print(os.path.basename(path), "G 0: advances %d cycles, play calls %d" % (
            sum(c for k, c, _ in rows if k == "advance"), sum(c for k, c, _ in rows if k == "play")))
    return "done"


def run(names):
    if os.environ.get("ZERO"):
        return totals(names)
    plain, buffered = T.buffered_builds()
    for path in names:
        zero = one_run(path, plain, buffered, 0)
        near = one_run(path, plain, buffered, G)
        arm, tests, tails = [], [], []
        for (k, a, _), (k2, b, m) in zip(zero, near):
            if k == "advance" and m.get("ymxr_bnarm"):
                arm.append((b - a, b, a))
            if k == "play" and (m.get("ymxr_pnhalt") or m.get("ymxr_pnswitch")):
                tests.append(b - a)
            if k == "play" and m.get("ymxr_ptailn"):
                tails.append((b - a, "start" if m.get("ymxr_pstart") else "hook"))
        other = [b - a for (k, a, _), (k2, b, m) in zip(zero, near)
                 if k == "advance" and not m.get("ymxr_bnarm") and not m.get("ymxr_bnmove")]
        print(os.path.basename(path), "G", G)
        if arm:
            d = sorted(x[0] for x in arm)
            print("  %d armings: the advance %d to %d cycles more (at G 0 %d to %d)" % (
                len(arm), d[0], d[-1], min(x[2] for x in arm), max(x[2] for x in arm)))
        print("  other advances: %d, differences %s" % (len(other), sorted(Counter(other).items())[:12]))
        if tests:
            print("  play calls with a test: %d, differences %d to %d" % (len(tests), min(tests), max(tests)))
        if tails:
            print("  play calls with the count's test: %s" % sorted(Counter(tails).items()))
    return "done"


T.near_runs = run
T.ticked_runs = run
T.main()
