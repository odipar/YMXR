"""The timer events by kind in each probe log named."""
import json, os, sys
from collections import Counter
P = [0, 4, 10, 16, 50, 64, 100, 200]
for path in sys.argv[1:]:
    c = Counter(); data = {}; reads = 0; ticks = 0
    for line in open(path):
        r = json.loads(line)
        if r[1] == "tick": ticks += 1; continue
        if r[1] == "read": reads += 1; continue
        if r[2] == "data":
            if r[5] == 0: data[r[3]] = True
            continue
        i, now, was, mode = r[3], r[4], r[5], r[6]
        claimed, mine = r[13], r[14]
        tag = "" if claimed else " (host's)"
        if not mine: continue
        if was and not mode:
            k = ("halt at a tick" if now else "stop at the frame") + tag; data[i] = False
        elif mode and not was:
            k = ("start, data loaded" if data.get(i) else "start, NO data since stop") + tag
        else:
            k = "select on running %d->%d%s" % (P[was & 7], P[mode & 7], tag)
        c[k] += 1
    keep = {k: v for k, v in c.items() if k.startswith("start, NO") or k.startswith("select")}
    print("%-48s ticks %5d reads %d %s" % (os.path.basename(path)[:-6], ticks, reads, keep))
