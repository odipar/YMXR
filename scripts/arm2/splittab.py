# splittab.py LOG...: the -split figures of several logs side by side, per
# tune: the advance at most, and the over at most and on average with
# its bound.
import re, sys, os
def read(f):
    t, over = {}, {}
    for l in open(f):
        p = l.split()
        if len(p) == 9 and p[1].isdigit():
            t[p[0][:30]] = int(p[4])
        m = re.match(r"(\S+)\s+(\d+) cycles over (on average|at most), past F \+ \d+%, (\d+)", l)
        if m:
            over[(m.group(1)[:30], m.group(3))] = (int(m.group(2)), int(m.group(4)))
    return t, over
logs = [read(f) for f in sys.argv[1:]]
names = [os.path.basename(f).replace(".log", "") for f in sys.argv[1:]]
print("tune | " + " | ".join("adv most %s" % n for n in names) + " | " +
      " | ".join("over most %s" % n for n in names) + " | bound most")
for k in logs[0][0]:
    bound = "-"
    cells = []
    for t, o in logs:
        cells.append(str(t.get(k, "-")))
    for t, o in logs:
        v = o.get((k, "at most"))
        cells.append(str(v[0]) if v else "within")
        if v:
            bound = v[1]
    print("%s | %s | %s" % (k, " | ".join(cells), bound))
