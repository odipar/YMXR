"""Figures of the survey's JSON lines: usage figures.py file.jsonl...

Per tune, CPU cycles of a call without the ticks inside it:
  plain     the call without the ring, on average and at most
  procedure the plain call up to its call of DTX's advance: the frame
            procedure and the claims, which a play call over a ring of
            decoded rows runs
  buffered  the buffered play call today
  waits     the buffered play call where each MFP write waits for the
            plain player's cycle of it: the plain call up to its last MFP
            write, then the buffered call's part after its own last one
  late      the MFP writes the buffered call makes later than the plain
            call, of all its MFP writes, and the most cycles late
"""
import json, sys

print("%-28s %6s %6s | %6s %6s | %6s %6s | %6s %6s | %6s %6s | %s" % (
    "tune", "plain", "most", "proc", "most", "buf", "most", "waits", "most",
    "MFPfr", "frames", "late"))
for path in sys.argv[1:]:
    for line in open(path):
        d = json.loads(line)
        c = d["costs"]
        if not c:
            continue
        n = len(c)
        plain = [x[0] - x[2] for x in c]
        buffered = [x[1] - x[3] for x in c]
        proc = [x[6] for x in c]
        waits = list(buffered)
        late, writes, most_late = 0, 0, 0
        by_frame = {f["frame"]: f for f in d["written"]}
        for k, x in enumerate(c):
            f = by_frame.get(k)
            if not f or not f["plain"] or not f["buffered"]:
                continue
            p_spent = sum(s for _, at, s in f["spent"][0] if at < f["plain"][-1][2])
            b_spent = sum(s for _, at, s in f["spent"][1] if at < f["buffered"][-1][2])
            p_last = f["plain"][-1][2] - p_spent
            b_last = f["buffered"][-1][2] - b_spent
            waits[k] = max(buffered[k], p_last + (buffered[k] - b_last))
            for (_, _, pc), (_, _, bc) in zip(f["plain"], f["buffered"]):
                writes += 1
                if bc > pc:
                    late += 1
                    most_late = max(most_late, bc - pc)
        print("%-28s %6.0f %6d | %6.0f %6d | %6.0f %6d | %6.0f %6d | %6d %6d | %d of %d, %d" % (
            d["tune"][:28], sum(plain) / n, max(plain), sum(proc) / n, max(proc),
            sum(buffered) / n, max(buffered), sum(waits) / n, max(waits),
            len(d["written"]), n, late, writes, most_late))
