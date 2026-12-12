"""The step-1 table of notes.md for MODE: per tune FRAME_MAX, the largest
and the average frame, the workspace, the core, and the resident bytes
of the buffered player with the default ring and of the plain twin.
step1.py MODE"""
import os, sys

M = "/Users/rapido/git/YMXR-473-work/mem/logs"
mode = sys.argv[1]
cores = {}
for line in open(os.path.join(M, "base-cores32.log")):
    f = line.split()
    cores[f[0]] = [int(x) for x in f[1:]]
deferfix = {"map": 5752, "mapabs": 5944, "plain": 3892, "abs": 3892}[mode]
pre = "YMXR_sndh" + ("-abs" if mode in ("mapabs", "abs") else "")
print("| tune | effects | `FRAME_MAX` | largest | average | workspace | core | resident | plain |")
print("|---|---|---|---|---|---|---|---|---|")
rows = []
for line in open(os.path.join(M, "base-frames-%s.log" % mode)):
    if not line.startswith("FRAMES "):
        continue
    f = line.split()
    d = {f[i]: f[i + 1] for i in range(2, len(f) - 1, 2)}
    fixed, state, fm = int(d["fixed"]), int(d["state"]), int(d["frame_max"])
    n = pre + ("-defer" if fixed == deferfix else "") + ("-map" if mode.startswith("map") else "") + "-buf"
    c = cores[n]
    res = c[0] + fixed + state + 5 * fm
    plain = c[1] + c[5] + state
    rows.append((res, plain))
    print("| %s | %s | %d | %s | %s | %d | %d | %d | %d |" % (
        f[1].replace("_", " "), d["effects"], fm, d["largest"], d["average"],
        fixed + state, c[0], res, plain))
