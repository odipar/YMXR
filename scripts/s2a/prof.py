"""The worst frames of a tune under -split, and the advance's cycles in
each routine of the worst: prof.py [-abs] tune [frames]."""
import sys, os, tempfile
sys.path.insert(0, os.path.join(os.environ.get("TREE", os.path.expanduser("~/git/YMXR-473")), "68k/test/emu"))
import test_ymxr as T
args = [a for a in sys.argv[1:] if not a.startswith("-")]
if "-abs" in sys.argv:
    T.DEFINES = T.DEFINES + ["-dYMXR_PCREL=0"]
sys.path.insert(0, os.path.join(T.DTX_REPO, "68k", "test", "emu"))
import test_dtx
T.with_movep(test_dtx)
plain, buffered = T.buffered_builds()
work = tempfile.mkdtemp(prefix="prof")
sy = buffered[1]
size = len(buffered[0])
labels = sorted((v, k) for k, v in sy.items()
                if isinstance(v, int) and 0 <= v < size and (k.startswith("ymxr_") or k.startswith("YMXR_")))
regions = {}
for i, (v, k) in enumerate(labels):
    end = labels[i + 1][0] if i + 1 < len(labels) else size
    if end > v:
        regions[k] = (T.CODE + v, T.CODE + end)
def run(target):
    pair = T.buffered_pair(args[0], work, plain, buffered, 1)
    _, one, other = pair
    c0, c1 = T.CyclesOn(test_dtx), T.CyclesOn(test_dtx)
    c0.attach(one)
    c1.attach(other, regions=regions)
    def spent(c, m, call):
        c._settle(None)
        before = c.cycles
        d0 = m.call(call, a0=T.BUFFERED_WS)
        c._settle(None)
        return d0, c.cycles - before
    rows = []
    prof = None
    global pprof
    for frame in range(T.BUFFERED_FRAMES):
        if frame == target:
            c1._settle(None)
            snap = dict(c1.spent)
        _, a = spent(c1, other, "advance")
        if frame == target:
            prof = {k: c1.spent[k] - snap[k] for k in c1.spent if c1.spent[k] != snap[k]}
        d0, p = spent(c0, one, "play")
        if frame == target:
            c1._settle(None)
            snap = dict(c1.spent)
        _, b = spent(c1, other, "play")
        if frame == target:
            pprof = {k: c1.spent[k] - snap[k] for k in c1.spent if c1.spent[k] != snap[k]}
        if d0 == 0xFFFFFFFF:
            break
        rows.append((a + b, a, b, p, frame))
    return rows, prof
rows, _ = run(-1)
rows.sort(reverse=True)
print("most plain", max(r[3] for r in rows))
for r in rows[:6]:
    print("both %d adv %d play %d plain %d frame %d" % r)
_, prof = run(rows[0][4])
for k, v in sorted(prof.items(), key=lambda x: -x[1]):
    print("%6d %s" % (v, k))
print("play")
for k, v in sorted(pprof.items(), key=lambda x: -x[1]):
    print("%6d %s" % (v, k))
