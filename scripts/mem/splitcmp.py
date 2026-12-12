"""The -split tables of a tree against base's: for each tune the advance
and the play call in cycles on average and at most, as the tree's figure
less base's; then the largest of each column over the tunes.
splitcmp.py BASELOG TREELOG"""
import sys


def table(path):
    out = {}
    for line in open(path):
        if line.startswith("tune ") or "left out" in line or line.startswith("F:") or "tunes," in line:
            continue
        name, rest = line[:35].strip(), line[35:].split()
        if len(rest) >= 6 and rest[0].isdigit():
            out[name] = [int(x) for x in rest[:6]]
    return out


a, b = table(sys.argv[1]), table(sys.argv[2])
cols = ("plain", "plain most", "adv", "adv most", "play", "play most")
print("%-36s %8s %8s %8s %8s" % ("tune", "adv", "adv most", "play", "play most"))
big = [0, 0, 0, 0]
for name in a:
    if name not in b:
        print("%-36s missing" % name)
        continue
    d = [b[name][i] - a[name][i] for i in (2, 3, 4, 5)]
    big = [max(x, y, key=abs) for x, y in zip(big, d)]
    print("%-36s %+8d %+8d %+8d %+8d" % (name, *d))
print("%-36s %+8d %+8d %+8d %+8d" % ("largest change", *big))
