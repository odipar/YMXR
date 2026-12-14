"""How long each chip register's value differs between the plain and the
buffered player, the ticks fired as -timed fires them, every frame of a
tune played whatever -timed finds. Each player's chip writes, of the call
and of the ticks, at their times; then the stretches where a register's
value differs in the two.

usage: differ.py [-map] [-framesN] [tunes]   One line a tune.
"""
import os, sys

ROOT = "/Users/rapido/git/YMXR"
sys.path.insert(0, os.path.join(ROOT, "68k", "test", "emu"))
sys.argv = ["test_ymxr.py", "-timed"] + sys.argv[1:]
import test_ymxr as T

MFP_HZ = 2457600.0
_fire = T.TimedTicks.fire


def fire(self, i, time, before):
    n = len(self.m.psg)
    _fire(self, i, time, before)
    self.log.extend((self.frame_at + time, r & 15, v) for r, v in self.ticks[-1][1])


T.TimedTicks.fire = fire


def stretches(a, b, end):
    """The stretches (start, length, register) where the two logs differ."""
    out = []
    for r in range(14):
        ea = [(t, v) for t, q, v in a if q == r]
        eb = [(t, v) for t, q, v in b if q == r]
        events = sorted([(t, 0, v) for t, v in ea] + [(t, 1, v) for t, v in eb])
        va = vb = None
        since = None
        for t, side, v in events:
            if side == 0:
                va = v
            else:
                vb = v
            differs = va != vb
            if differs and since is None:
                since = t
            elif not differs and since is not None:
                out.append((since, t - since, r))
                since = None
        if since is not None:
            out.append((since, end - since, r))
    return out


import bisect, math


def value(log, r, t):
    """Register r's value at time t in a log, or None before its first write."""
    times = log.index.setdefault(r, [x for x, q, _ in log if q == r])
    values = log.values.setdefault(r, [v for _, q, v in log if q == r])
    i = bisect.bisect_right(times, t) - 1
    return values[i] if i >= 0 else None


class Log(list):
    def __init__(self):
        super().__init__()
        self.index, self.values = {}, {}


def heard_in(log, r, t):
    """Whether register r reaches the output at t in one log: a voice's tone
    period with the voice's tone on and its volume above 0, the noise
    period with a voice's noise on and its volume above 0, a volume above
    0, the envelope with a voice on the envelope."""
    mix = value(log, 7, t) or 0
    vol = [value(log, 8 + k, t) or 0 for k in range(3)]
    if r < 6:
        k = r // 2
        return mix >> k & 1 == 0 and vol[k] != 0
    if r == 6:
        return any(mix >> (3 + k) & 1 == 0 and vol[k] != 0 for k in range(3))
    if r == 7:
        return any(vol)
    if r < 11:
        return True
    return any(v & 16 for v in vol)


def audible(a, b, s):
    t = s[0] + s[1] / 2
    return heard_in(a, s[2], t) or heard_in(b, s[2], t)


def pitch(a, b, s):
    """The two tone periods in cents apart, for a tone register."""
    if s[2] >= 6:
        return None
    k, t = s[2] // 2, s[0] + s[1] / 2
    p = [(value(x, 2 * k, t) or 0) + 256 * ((value(x, 2 * k + 1, t) or 0) & 15) for x in (a, b)]
    if 0 in p:
        return None
    return abs(1200 * math.log2(p[0] / p[1]))


def survey(names):
    sys.path.insert(0, os.path.join(T.DTX_REPO, "68k", "test", "emu"))
    import test_dtx
    T.with_movep(test_dtx)
    plain, buffered = T.buffered_builds()
    work = T.tempfile.mkdtemp(prefix="ymxr-differ")
    most = T.buffered_frames()
    print("%-28s %6s  %5s %5s %6s %8s %8s %8s  %s" % (
        "tune", "frames", ">1ms", "heard", "cents", "longest", "total", "share", "registers over 1 ms"))
    for path in names:
        name = os.path.basename(path)
        pair = T.buffered_pair(path, work, plain, buffered, T.BUFFERED_AHEAD)
        if isinstance(pair, str):
            continue
        tune, one, other = pair
        watch = T.Advances(other, other.symbols)
        timed = []
        for m in (one, other):
            timers = T.Timers.of_machine(m, tune.effects, T.claims_of(
                m, T.BUFFERED_WS, m.symbols, tune.claim_list is not None))
            timers.apply(m.mfp)
            t = T.TimedTicks(test_dtx, m, timers)
            t.log, t.frame_at = Log(), 0.0
            timed.append(t)
        clocks = T.host_length(tune.rate) / 65536.0
        while watch.advance(name):
            pass
        played = 0
        for frame in range(most):
            watch.advance(name)
            results = []
            for t in timed:
                t.frame_at = frame * clocks
                start = t.c.cycles
                results.append(t.play())
                if t.c.pending is not None:
                    t.c._settle(None)
                t.log.extend((t.frame_at + (c - start) * T.MFP_PER_CPU, w[1] & 15, w[2])
                             for c, _, w in t.m.timed if w[0] == "psg")
            for t in timed:
                t.after(clocks)
            played += 1
            if results[0] != 0 or results[1] != 0:
                break
        end = played * clocks
        out = stretches(timed[0].log, timed[1].log, end)
        long = [s for s in out if s[1] > MFP_HZ / 1000]
        heard = [s for s in long if audible(timed[0].log, timed[1].log, s)]
        cents = [c for c in (pitch(timed[0].log, timed[1].log, s) for s in heard) if c is not None]
        regs = sorted(set(r for _, _, r in long))
        longest = max(out, key=lambda s: s[1]) if out else (0, 0, None)
        total = sum(s[1] for s in out)
        print("%-28s %6d  %5d %5d %6s %7.2fms %7.1fms %7.3f%%  %s%s" % (
            name[:28], played, len(long), len(heard),
            "%.0f" % max(cents) if cents else "-", longest[1] * 1000 / MFP_HZ, total * 1000 / MFP_HZ,
            100.0 * total / end / 14, ",".join("R%d" % r for r in regs),
            "  longest R%d at frame %d" % (longest[2], longest[0] / clocks) if out else ""))
        if os.environ.get("DETAIL"):
            ms = MFP_HZ / 1000
            for st, ln, r in sorted(heard, key=lambda s: -s[1])[:12]:
                t = st + ln / 2
                print("   frame %4d +%5.2fms R%-2d %6.2fms  plain %s  buffered %s  R7 %s/%s vol %s/%s" % (
                    st // clocks, (st % clocks) / ms, r, ln / ms,
                    value(timed[0].log, r, t), value(timed[1].log, r, t),
                    value(timed[0].log, 7, t), value(timed[1].log, 7, t),
                    [value(timed[0].log, 8 + k, t) for k in range(3)],
                    [value(timed[1].log, 8 + k, t) for k in range(3)]))
        sys.stdout.flush()
    return ""


T.timed_runs = survey
T.tempfile.tempdir = T.tempfile.mkdtemp(prefix="ymxr-differ-run-")
T.main()
