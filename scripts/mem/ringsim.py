"""A ring of frames of their size, from the frames the advance wrote on
base (frames.py, FRAMESEQ). For each tune of LOG, its frames in SEQDIR:
the bytes of AHEAD frames in a row, on average and at most; the frames
ahead on the default ring of (AHEAD + 1) FRAME_MAX bytes, at least and on
average; and the least ring, even, that keeps AHEAD frames ahead over
the frames of the run. The ring follows the advance of tree-packed: a
frame begins at the write index, the next index is past its bytes, or 0
where fewer than FRAME_MAX bytes are left past it; the advance writes
where the read index is the write index, is past it by more than
FRAME_MAX, or is before it other than at 0, or at 0 with the write index
at the ring's bytes less 2 FRAME_MAX or below. Each frame play reads one
frame, then the advance writes until the ring is full.
With SLOTS a log of tree-bound's frames.py, the room is each tune's
slot there in place of FRAME_MAX, as a ring of tree-packed on tree-bound
would have it. ringsim.py LOG SEQDIR [AHEAD [SLOTS]]"""
import os, sys
from collections import deque

AHEAD = int(sys.argv[3]) if len(sys.argv) > 3 else 4
SLOTS = {}
if len(sys.argv) > 4:
    for line in open(sys.argv[4]):
        if line.startswith("FRAMES "):
            f = line.split()
            SLOTS[f[1]] = int(f[f.index("slot") + 1])


def run(sizes, fm, ring, least=0):
    """The frames ahead after each refill, with the index of the next
    frame to write, as a list, on a ring of RING bytes; None where the
    ring is below 2 FRAME_MAX, and with LEAST the list up to the first
    refill short of LEAST frames ahead before the end of the run."""
    ring &= ~1
    lim1, lim2 = ring - fm, ring - 2 * fm
    if lim2 < 0:
        return None
    q = deque()
    r = w = 0
    nxt, n = 0, len(sizes)
    counts = []
    while True:
        while nxt < n:
            if r > w:
                if r - w <= fm:
                    break
            elif r == w:
                if q:
                    break
            elif r == 0 and w > lim2:
                break
            q.append(w)
            e = w + sizes[nxt]
            w = 0 if e > lim1 else e
            nxt += 1
        if not q:
            return counts
        counts.append((len(q), nxt))
        if len(q) < least and nxt < n:
            return counts
        q.popleft()
        r = q[0] if q else w


def keeps(sizes, fm, ring):
    counts = run(sizes, fm, ring, AHEAD)
    if counts is None:
        return False
    # Ahead frames where the run has them: the tail of the run is left out.
    return all(c >= AHEAD for c, n in counts if n < len(sizes))


def least(sizes, fm):
    """The least ring from which each even ring of the next 512 bytes,
    and each 64 bytes past them up to (AHEAD + 1) FRAME_MAX, keeps AHEAD
    frames ahead."""
    top = (AHEAD + 1) * fm
    ring = 2 * fm
    while True:
        while not keeps(sizes, fm, ring):
            ring += 2
        later = list(range(ring + 2, ring + 512, 2)) + list(range(ring + 512, top + 1, 64))
        failed = [n for n in later if not keeps(sizes, fm, n)]
        if not failed:
            return ring
        ring = failed[-1] + 2


print("%-44s %5s %6s %5s %6s %5s %5s %6s %6s" % (
    "tune", "FM", "avg", "max", "4avg", "4max", "least", "ahead", "5FMmin"))
rows = []
for line in open(sys.argv[1]):
    if not line.startswith("FRAMES "):
        continue
    f = line.split()
    name, fm = f[1], int(f[f.index("frame_max") + 1])
    if SLOTS:
        if name not in SLOTS:
            continue
        fm = SLOTS[name]
    sizes = [int(x) for x in open(os.path.join(sys.argv[2], name + ".seq")).read().split()]
    windows = [sum(sizes[i:i + AHEAD]) for i in range(len(sizes) - AHEAD + 1)]
    ring = least(sizes, fm)
    every = run(sizes, fm, (AHEAD + 1) * fm)
    counts = [c for c, n in every if n < len(sizes)] or [c for c, n in every]
    rows.append((name, fm, sum(sizes) / len(sizes), max(sizes),
                 sum(windows) / len(windows), max(windows), ring,
                 sum(counts) / len(counts), min(counts)))
    print("%-44s %5d %6.1f %5d %6.1f %5d %5s %6.1f %5d" % (
        name[:44], fm, rows[-1][2], rows[-1][3], rows[-1][4], rows[-1][5],
        ring, rows[-1][7], rows[-1][8]))
if rows:
    print("tunes %d, least ring at most %d, on average %.0f; default ring %d to %d bytes"
          % (len(rows), max(r[6] for r in rows), sum(r[6] for r in rows) / len(rows),
             min((AHEAD + 1) * r[1] for r in rows), max((AHEAD + 1) * r[1] for r in rows)))
