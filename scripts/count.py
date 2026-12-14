"""What option 1's count of the plain player's cycles would run: per frame
of the plain call, from its entry to its call of DTX's advance, the
instructions, the control transfers, the conditional branches and the
instructions of a data-dependent cost (mulu, muls, divu, divs, a shift
by a register), the ticks inside the call left out; the call's MFP writes
and its writes a tick reads (the code range and the vectors), and the
cycle of the last of each, the ticks before it left out.

usage: count.py [-map] [-defer] [-framesN] [tunes]   One line a tune.
"""
import os, sys

ROOT = "/Users/rapido/git/YMXR"
sys.path.insert(0, os.path.join(ROOT, "68k", "test", "emu"))
sys.argv = ["test_ymxr.py", "-timed"] + sys.argv[1:]
import test_ymxr as T

state = dict(on=False, tick=0)
_fire = T.TimedTicks.fire


def fire(self, i, time, before):
    start = self.c.cycles
    _fire(self, i, time, before)
    if self.calling:
        state["tick"] += self.c.cycles - start


T.TimedTicks.fire = fire


def kind(op):
    """'d' a conditional branch or a dbcc, 't' another control transfer,
    'v' a data-dependent cost, None the rest."""
    if op & 0xF000 == 0x6000:
        return "t" if (op >> 8) & 0xF in (0, 1) else "d"
    if op & 0xF0F8 == 0x50C8:
        return "d"
    if op & 0xFF80 == 0x4E80 or op in (0x4E75, 0x4E73):
        return "t"
    if op & 0xF0C0 == 0xC0C0 or op & 0xF0C0 == 0x80C0:
        return "v"
    if op & 0xF000 == 0xE000 and op & 0x00C0 != 0x00C0 and op & 0x0020:
        return "v"
    return None


def survey(names):
    sys.path.insert(0, os.path.join(T.DTX_REPO, "68k", "test", "emu"))
    import test_dtx
    T.with_movep(test_dtx)
    plain, buffered = T.buffered_builds()
    work = T.tempfile.mkdtemp(prefix="ymxr-count")
    most = T.buffered_frames()
    sites = set()
    head = ("tune", "instr", "most", "branch", "most", "trans", "var", "most",
            "mfp", "most", "cyc", "most", "all", "most", "cyc", "most")
    print("%-26s" % head[0] + " ".join("%6s" % h for h in head[1:]))
    for path in names:
        name = os.path.basename(path)
        pair = T.buffered_pair(path, work, plain, buffered, T.BUFFERED_AHEAD)
        if isinstance(pair, str):
            continue
        tune, one, other = pair
        timers = T.Timers.of_machine(one, tune.effects, T.claims_of(
            one, T.BUFFERED_WS, one.symbols, tune.claim_list is not None))
        timers.apply(one.mfp)
        t = T.TimedTicks(test_dtx, one, timers)
        stop = T.CODE + one.symbols["ymxr_call"]
        low, high = T.CODE, T.CODE + one.size
        n = {}

        def code(mu, address, size, data):
            if not t.calling or one.rte_at is not None or not state["on"]:
                return
            if address == stop:
                state["on"] = False
                return
            n["i"] += 1
            k = kind(int.from_bytes(mu.mem_read(address, 2), "big"))
            if k:
                n[k] += 1
                if k == "d":
                    sites.add((one.size, address - T.CODE))

        def mark(which):
            def written(mu, access, address, size, value, data):
                if t.calling and one.rte_at is None and state["on"]:
                    n[which] += 1
                    n[which + "@"] = t.c.cycles - t_start[0] - state["tick"]
            return written

        t_start = [0]
        one.mu.hook_add(T.UC_HOOK_CODE, code)
        for begin, end in ((0, 0xFFF), (low, high - 1)):
            one.mu.hook_add(T.UC_HOOK_MEM_WRITE, mark("all"), begin=begin, end=end)
        one.mu.hook_add(T.UC_HOOK_MEM_WRITE, mark("mfp"), begin=0xFFFFFA00, end=0xFFFFFA3F)
        clocks = T.host_length(tune.rate) / 65536.0
        rows = []
        for frame in range(most):
            if t.c.pending is not None:
                t.c._settle(None)
            n.clear()
            n.update({"i": 0, "d": 0, "t": 0, "v": 0, "mfp": 0, "all": 0, "mfp@": 0, "all@": 0})
            state.update(on=True, tick=0)
            t_start[0] = t.c.cycles
            result = t.play()
            state["on"] = False
            t.after(clocks)
            # a write a tick reads includes the MFP writes
            rows.append((n["i"], n["d"], n["t"], n["v"], n["mfp"], n["mfp@"],
                         n["all"] + n["mfp"], max(n["all@"], n["mfp@"])))
            if result != 0:
                break
        k = len(rows)
        avg = lambda j: sum(r[j] for r in rows) / k
        top = lambda j: max(r[j] for r in rows)
        print("%-26s" % name[:26] + " ".join("%6.0f %6d" % (avg(j), top(j)) if j != 2 else "%6.0f" % avg(j)
                                            for j in range(8)).replace("  ", " ", 0))
        sys.stdout.flush()
    for size in sorted(set(s for s, _ in sites)):
        print("core of %d bytes: %d distinct conditional branches reached" % (size, sum(1 for s, _ in sites if s == size)))
    return ""


T.timed_runs = survey
T.tempfile.tempdir = T.tempfile.mkdtemp(prefix="ymxr-count-run-")
T.main()
