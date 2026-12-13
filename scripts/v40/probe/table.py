"""table.py BASE.log TREE.log: the advance's cycles of two runs of -map
-split, a row a tune, in the table of p3b/notes.md: the plain call on
average, the advance on average and at most on each, and the advance and
the play call at most over the plain call at most on each. Then the mean
advance over the tunes of both."""
import re, sys


def rows(path):
    out = {}
    for line in open(path):
        m = re.match(r"(.{34}) +(\d+) +(\d+) +(\d+) +(\d+) +(\d+) +(\d+) +([\d.]+)% +([\d.]+)%$",
                     line.rstrip("\n"))
        if m:
            out[m.group(1).strip()] = [int(x) for x in m.groups()[1:7]] + [m.group(9)]
    return out


base, tree = rows(sys.argv[1]), rows(sys.argv[2])
print("| tune | plain avg | adv avg base | adv avg tree | adv most base | adv most tree |"
      " over at most base | over at most tree |")
print("|---|---|---|---|---|---|---|---|")
sb = st = n = 0
for name in base:
    if name not in tree:
        continue
    b, t = base[name], tree[name]
    print("| %s | %d | %d | %d | %d | %d | %s%% | %s%% |" % (name, b[0], b[2], t[2], b[3], t[3],
                                                         b[6], t[6]))
    sb += b[2]; st += t[2]; n += 1
print("mean adv: base %d tree %d (%+d) over %d tunes" % (sb / n, st / n, st / n - sb / n, n))
