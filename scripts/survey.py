"""The play call's MFP writes, plain against buffered, with the CPU cycle
of each from the call's start, the ticks fired as -timed fires them.

usage: survey.py [-map] [-defer] [-framesN] [tunes]   (the rig's switches)

One JSON line a tune: frames, the frames with an MFP write of the call,
and for each such frame the writes of both players, each
[address, value, cycle]. A summary line a tune on stderr.
"""
import json, os, sys

ROOT = "/Users/rapido/git/YMXR"
sys.path.insert(0, os.path.join(ROOT, "68k", "test", "emu"))
out_path = os.environ.get("SURVEY_OUT")
sys.argv = ["test_ymxr.py", "-timed"] + sys.argv[1:]
import test_ymxr as T


_fire = T.TimedTicks.fire


def fire(self, i, time, before):
    """A tick inside or after the call, its cycles counted (survey)."""
    start = self.c.cycles
    _fire(self, i, time, before)
    if self.calling:
        self.spent.append((before, start - self.call_start, self.c.cycles - start))


T.TimedTicks.fire = fire


def survey(names):
    sys.path.insert(0, os.path.join(T.DTX_REPO, "68k", "test", "emu"))
    import test_dtx
    T.with_movep(test_dtx)
    plain, buffered = T.buffered_builds()
    work = T.tempfile.mkdtemp(prefix="ymxr-survey")
    most = T.buffered_frames()
    out = open(out_path, "a") if out_path else sys.stdout

    for path in names:
        name = os.path.basename(path)
        builds = (plain, buffered)
        pair = T.buffered_pair(path, work, *builds, T.BUFFERED_AHEAD)
        if isinstance(pair, str):
            print("%-40s left out: %s" % (name, pair), file=sys.stderr)
            continue
        tune, one, other = pair
        watch = T.Advances(other, other.symbols)
        timed = []
        for m in (one, other):
            timers = T.Timers.of_machine(m, tune.effects, T.claims_of(
                m, T.BUFFERED_WS, m.symbols, tune.claim_list is not None))
            timers.apply(m.mfp)
            timed.append(T.TimedTicks(test_dtx, m, timers))
        reached = {}

        def at_call(mu, address, size, data, m=one):
            reached.setdefault("call", m.counter.cycles)

        site = T.CODE + one.symbols["ymxr_call"]
        one.mu.hook_add(T.UC_HOOK_CODE, at_call, begin=site, end=site)
        clocks = T.host_length(tune.rate) / 65536.0
        while watch.advance(name):
            pass
        frames = []
        costs = []
        played = 0
        for frame in range(most):
            watch.advance(name)
            calls = []
            reached.clear()
            for t in timed:
                start = t.call_start = t.c.cycles
                t.spent = []
                result = t.play()
                if t.c.pending is not None:
                    t.c._settle(None)
                calls.append((result, [(w[1], w[2], c - start) for c, _, w in t.m.timed
                                       if w[0] == "mfp"], len(t.ticks), t.c.cycles - start,
                              t.spent, [c - start for c, _, w in t.m.timed]))
            for t in timed:
                t.after(clocks)
            played += 1
            procedure = reached["call"] - timed[0].call_start if "call" in reached else calls[0][3]
            before = sum(c for _, at, c in calls[0][4] if at < procedure)
            costs.append([calls[0][3], calls[1][3],
                          sum(s for _, _, s in calls[0][4]), sum(s for _, _, s in calls[1][4]),
                          calls[0][5][-1] if calls[0][5] else 0, calls[1][5][-1] if calls[1][5] else 0,
                          procedure - before])
            if calls[0][1] or calls[1][1]:
                frames.append(dict(frame=frame, plain=calls[0][1], buffered=calls[1][1],
                                   ticks=[calls[0][2], calls[1][2]], spent=[calls[0][4], calls[1][4]],
                                   cost=costs[-1]))
            if calls[0][0] != 0 or calls[1][0] != 0:
                break
        out.write(json.dumps(dict(tune=name, frames=played, written=frames, costs=costs)) + "\n")
        out.flush()
        same = sum(1 for f in frames if [w[:2] for w in f["plain"]] == [w[:2] for w in f["buffered"]])
        print("%-40s %5d frames, %4d with MFP writes, %4d the same writes" % (
            name, played, len(frames), same), file=sys.stderr)
    return ""


T.timed_runs = survey
T.tempfile.tempdir = T.tempfile.mkdtemp(prefix="ymxr-survey-run-")
T.main()
