"""The unicorn probes of the old and the new rig against each other: the
ticks a frame by effect where they differ, and the timer events by kind."""
import json
import sys
from collections import Counter, defaultdict

out = sys.argv[1]
PRESCALER = [0, 4, 10, 16, 50, 64, 100, 200]


def load(path):
    ticks = defaultdict(lambda: [0, 0, 0, 0])
    events = []
    reads = 0
    for line in open(path):
        rec = json.loads(line)
        f, kind = rec[0], rec[1]
        if kind == "tick":
            ticks[f][rec[2]] += 1
        elif kind == "read":
            reads += 1
        elif kind in ("uni",):
            events.append(rec)
    return ticks, events, reads


def kinds(events):
    """Each control event: halt, start (with the data written while
    stopped or without), select on a running timer."""
    c = Counter()
    listed = []
    data_since = {}
    for rec in events:
        f, tag, what = rec[0], rec[1], rec[2]
        if what == "data":
            i, now, mode, value = rec[3], rec[4], rec[5], rec[6]
            if mode == 0:
                data_since[i] = True
            continue
        i, now, was, mode, rem0, rem1, count0, count1, left, loaded, claimed, mine = rec[3:15]
        if not mine:
            continue
        if was and not mode:
            k = "halt at a tick" if now else "stop by the frame"
            data_since[i] = False
        elif mode and not was:
            k = "start, data written while stopped" if data_since.get(i) else "start, no data since the stop"
        else:
            k = "select on a running timer, %d->%d" % (PRESCALER[was & 7], PRESCALER[mode & 7])
        c[k] += 1
        listed.append((-1 if f is None else f, i, k, now, rem0, rem1))
    return c, listed


for tune in sys.argv[2:]:
    to, eo, ro = load("%s/uni-old-%s.jsonl" % (out, tune))
    tn, en, rn = load("%s/uni-new-%s.jsonl" % (out, tune))
    frames = sorted(set(to) | set(tn))
    print("=== %s: old %d ticks, new %d ticks; reads of a data register: old %d new %d"
          % (tune, sum(map(sum, to.values())), sum(map(sum, tn.values())), ro, rn))
    co, lo = kinds(eo)
    cn, ln = kinds(en)
    print("  events (new rig):", dict(cn))
    diffs = [(f, to[f], tn[f]) for f in frames if to[f] != tn[f]]
    print("  frames that differ: %d" % len(diffs))
    for f, a, b in diffs[:12]:
        print("    frame %d old %s new %s" % (f, a, b))
    # the events in the frames just before the first differences
    firsts = sorted({f for f, _, _ in diffs})[:3]
    for f in firsts:
        near = [e for e in ln if f - 3 <= e[0] <= f]
        for e in near:
            print("      new event frame %d effect %d %s now=%.0f rem %.0f -> %.0f" % e)
        near = [e for e in lo if f - 3 <= e[0] <= f]
        for e in near:
            print("      old event frame %d effect %d %s now=%.0f rem %.0f -> %.0f" % e)
