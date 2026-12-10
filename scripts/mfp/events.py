"""Hatari's timers around each control write of a full trace: for a select
written to a running timer, the time to the next timeout as Hatari fired
it, against the time each model puts it at; for a start from a stop, the
count Hatari started from and the count the stop left. Times in MFP clocks.

argv: the trace, then -v for every event."""
import re
import sys
from collections import Counter

CPU = 8021247.0
MFP = 2457600.0
K = MFP / CPU                           # MFP clocks a CPU cycle
FRAME = 313 * 512
P = [0, 4, 10, 16, 50, 64, 100, 200]
NAME = {4: "A", 5: "B", 6: "C", 7: "D"}
CTRL = {"tacr": [4], "tbcr": [5], "tcdcr": [6, 7]}

START = re.compile(r"^mfp (start|stop) (AB|CD) handler=(\d+) data=(\d+) ctrl=(\d+) "
                   r"timer_cyc=(\d+) pending_cyc=(-?\d+) video_cyc=(\d+) .*first=(true|false)")
WRITE = re.compile(r"^mfp write (tacr|tbcr|tcdcr|tadr|tbdr|tcdr|tddr) [0-9a-f]+=0x([0-9a-f]+) "
                   r"video_cyc=(\d+)")
READ = re.compile(r"^mfp read (AB|CD) handler=(\d+) data=(\d+) ctrl=(\d+) timer_cyc=(\d+) "
                  r"video_cyc=(\d+)")
CYC = re.compile(r"video_cyc=(\d+)")

path = sys.argv[1]
verbose = "-v" in sys.argv
wraps, seen = 0, 0


def clock(video):
    """A video cycle as MFP clocks from the trace's first video frame."""
    global wraps, seen
    if video < seen - FRAME // 2:
        wraps += 1
    seen = video
    return (wraps * FRAME + video) * K


# per handler: the control (0 to 7), the time of the last timeout or start
# and its period, the data register, the main counter at the last stop
state = {h: dict(ctrl=0, last=None, period=None, data=None, stopped=None, pending=None, loaded=False)
         for h in (4, 5, 6, 7)}
events = []
for line in open(path, errors="replace"):
    m = START.match(line)
    if m:
        h = int(m.group(3))
        if h not in state:
            continue
        s = state[h]
        t = clock(int(m.group(8)))
        data, ctrl, cyc, first = int(m.group(4)), int(m.group(5)), int(m.group(6)), m.group(9)
        if s["pending"] is not None:
            # the start Hatari made at a control write
            kind, tw, was, now, before = s["pending"]
            s["pending"] = None
            events.append(dict(kind=kind, h=h, t=tw, was=was, now=now, hdata=data, before=before,
                               tdr=s["data"], stopped=s["stopped"], next=None, loaded=s["loaded"]))
        if first == "false" and cyc:
            # a timeout: the previous event's next fire is here
            for e in reversed(events):
                if e["h"] == h:
                    if e["next"] is None:
                        e["next"] = t
                    break
        if cyc:
            s["last"], s["period"] = t, cyc
        continue
    m = READ.match(line)
    if m:
        h = int(m.group(2))
        if h in state:
            state[h]["stopped"] = int(m.group(3))
        continue
    m = WRITE.match(line)
    if not m:
        c = CYC.search(line)
        if c:
            clock(int(c.group(1)))
        continue
    reg, value, t = m.group(1), int(m.group(2), 16), clock(int(m.group(3)))
    if reg in ("tadr", "tbdr", "tcdr", "tddr"):
        h = {"tadr": 4, "tbdr": 5, "tcdr": 6, "tddr": 7}[reg]
        state[h]["data"] = value or 256
        if state[h]["ctrl"] == 0:
            state[h]["stopped"] = value
            state[h]["loaded"] = True
        continue
    for h in CTRL[reg]:
        s = state[h]
        new = (value >> 4) & 7 if h == 6 else value & (7 if h == 7 else 15)
        if new == s["ctrl"]:
            continue
        was = s["ctrl"]
        # the time to the fire the running timer had due
        before = None
        if was and 1 <= was <= 7 and s["last"] is not None:
            before = s["last"] + s["period"] - t
        if was and not new:
            kind = "stop"
        elif new and not was:
            kind = "start"
        else:
            kind = "select"
        s["ctrl"] = new
        s["pending"] = (kind, t, was, new, before)
        if kind == "stop":
            s["loaded"] = False
        if kind == "stop":
            s["pending"] = None
            events.append(dict(kind=kind, h=h, t=t, was=was, now=new, hdata=None, before=before,
                               tdr=s["data"], stopped=None, next=None))

tally = Counter()
ERR = {}
for e in events:
    if e["kind"] == "select" and e["before"] is not None and e["next"] is not None:
        Pw, Pn = P[e["was"] & 7], P[e["now"] & 7]
        got = e["next"] - e["t"]
        count = -(-e["before"] // Pw)               # the main counter at the write
        guesses = {
            "keeps the count (datasheet)": count * Pn,
            "rescaled phase (new rig)": e["before"] * Pn / Pw,
            "keeps the time (old unicorn)": e["before"],
            "stale counter x new prescaler (Hatari source)": e["hdata"] * Pn,
        }
        best = min(guesses, key=lambda k: abs(guesses[k] - got))
        tie = e["hdata"] == count
        tally[("select", best + (", the stored counter equals the count" if tie else ", the stored counter differs from the count"))] += 1
        for k in ("rescaled phase (new rig)", "keeps the time (old unicorn)"):
            ERR.setdefault(k, []).append(abs(guesses[k] - got))
        ERR.setdefault("periods", []).append(got)
        if verbose or tally[("select", best)] <= 2:
            print("timer %s select %d->%d at %.0f: time left %.0f (count %d, TDR %s), Hatari "
                  "restarts from %d, next fire after %.0f; %s" % (
                      NAME[e["h"]], Pw, Pn, e["t"], e["before"], count, e["tdr"], e["hdata"], got,
                      ", ".join("%s %.0f" % (k, v) for k, v in guesses.items())))
    elif e["kind"] == "start":
        tally[("start", ("after a load" if e["loaded"] else "WITHOUT a load since the stop") + (", from the stored count" if (e["hdata"] or 256) == (e["stopped"] or 256) else ", from another count") + " (timer %s)" % NAME[e["h"]])] += 1
        if verbose:
            print("timer %s start %d at %.0f: Hatari starts from %s, the stop or load left %s, "
                  "TDR %s, next fire after %s" % (NAME[e["h"]], P[e["now"] & 7], e["t"], e["hdata"],
                                                  e["stopped"], e["tdr"],
                                                  e["next"] and round(e["next"] - e["t"])))
    elif e["kind"] == "stop":
        tally[("stop", "")] += 1
for k, v in sorted(tally.items()):
    print("  %s %s: %d" % (k[0], k[1], v))

for k, v in ERR.items():
    if k != "periods":
        print("  %s: off Hatari's next fire by %.0f MFP clocks on average, %.0f at most, over %d selects" % (k, sum(v) / len(v), max(v), len(v)))
