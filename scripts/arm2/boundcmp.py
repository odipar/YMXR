# boundcmp.py BASE TREE: the -split per-tune lines of two logs, the tunes
# where the tree's advance or play, on average or at most, is above the
# base's, and the totals of the advance on average.
import sys
def read(f):
    t = {}
    for l in open(f):
        p = l.split()
        if len(p) >= 9 and all(x.isdigit() for x in p[-8:-2]) and p[-1].endswith("%"):
            t["%3d %s" % (len(t), " ".join(p[:-8]))] = [int(x) for x in p[-8:-2]]
    return t
a, b = read(sys.argv[1]), read(sys.argv[2])
up = 0
for k in a:
    if k not in b: print(k, "missing"); continue
    x, y = a[k], b[k]
    if x[0:2] != y[0:2]: print(k, "plain differs", x[0:2], y[0:2])
    d = [y[i] - x[i] for i in range(2, 6)]
    if any(v > 0 for v in d):
        up += 1; print("%-36s adv avg %+d most %+d play avg %+d most %+d" % (k, *d))
print("tunes:", len(a), "with a rise:", up)
print("advance on average, sum over tunes: base %d tree %d" % (sum(v[2] for v in a.values()), sum(b[k][2] for k in a if k in b)))
