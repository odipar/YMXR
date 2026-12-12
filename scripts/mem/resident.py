"""Total resident memory per tune: the buffered core's bytes (an SNDH
core of cores32.sh), the workspace (YMXR_FIXED and the state block) and
the default ring of 5 slots, on base and on each tree; the plain twin's
core and workspace beside them. resident.py MODE, MODE map, mapabs,
plain or abs; reads mem/logs."""
import os, sys

M = "/Users/rapido/git/YMXR-473-work/mem/logs"
mode = sys.argv[1]


def cores(tag):
    out = {}
    for line in open(os.path.join(M, tag + "-cores32.log")):
        f = line.split()
        out[f[0]] = [int(x) if x.lstrip("-").isdigit() else x for x in f[1:]]
    return out


def frames(path):
    out = {}
    if not os.path.exists(path):
        return out
    for line in open(path):
        if line.startswith("FRAMES "):
            f = line.split()
            d = {f[i]: f[i + 1] for i in range(2, len(f) - 1, 2)}
            out[f[1]] = d
    return out


def ringsim(path):
    out = {}
    for line in open(path):
        f = line.split()
        if len(f) == 9 and f[1].isdigit():
            out[f[0]] = int(f[6])
    return out


def name(fixed, defer):
    abs_ = mode in ("mapabs", "abs")
    m = mode in ("map", "mapabs")
    n = "YMXR_sndh" + ("-abs" if abs_ else "") + ("-defer" if defer else "") + ("-map" if m else "") + "-buf"
    return n


base, core = cores("base"), {t: cores(t) for t in ("bound", "packed", "wsone", "core")}
fb = frames(os.path.join(M, "base-frames-%s.log" % mode))
fs = frames(os.path.join(M, "bound-frames-%s.log" % mode))
rs = ringsim(os.path.join(M, "base-ringsim-%s.log" % mode))
deferfix = {"map": 5752, "mapabs": 5944, "plain": 3892, "abs": 3892}[mode]
print("%-40s %6s %6s %6s %6s %6s | %6s %6s %6s %6s %6s" % (
    "tune", "core", "work", "ring", "total", "plain", "bound", "packed", "wsone", "core", "slot"))
tot = {k: [] for k in ("base", "bound", "packed", "wsone", "core", "plain")}
for t, d in fb.items():
    fixed, state, fm = int(d["fixed"]), int(d["state"]), int(d["frame_max"])
    n = name(fixed, fixed == deferfix)
    c = base[n][0]
    plain = base[n][1] + base[n][5] + state
    b = c + fixed + state + 5 * fm
    slot = int(fs[t]["slot"]) if t in fs and "slot" in fs[t] else None
    bound = core["bound"][n][0] + fixed + state + 5 * slot if slot else None
    k = t[:44]
    packed = core["packed"][n][0] + fixed + state + rs[k] if k in rs else None
    wsone = core["wsone"][n][0] + core["wsone"][n][4] + state + 5 * fm
    cc = core["core"][n][0] + fixed + state + 5 * fm
    for key, v in (("base", b), ("bound", bound), ("packed", packed), ("wsone", wsone), ("core", cc), ("plain", plain)):
        if v is not None:
            tot[key].append(v)
    print("%-40s %6d %6d %6d %6d %6d | %6s %6s %6d %6d %6s" % (
        t[:40], c, fixed + state, 5 * fm, b, plain, bound, packed, wsone, cc, slot))
print("on average: " + ", ".join("%s %.0f" % (k, sum(v) / len(v)) for k, v in tot.items() if v))
