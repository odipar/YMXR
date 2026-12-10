"""Sizes of each non-local text label up to ymxr_handlers in two listings'
.syms files (name hexaddr), and their difference by name."""
import sys
def load(p):
    s = {}
    for line in open(p):
        n, a = line.split()
        if "." in n or n.startswith("zz_"):
            continue
        s[n] = int(a, 16)
    return s
def sizes(s):
    h = s["ymxr_handlers"]
    order = sorted((a, n) for n, a in s.items() if a <= h)
    # group labels at the same address: keep the first name
    out, seen = {}, {}
    addrs = sorted(set(a for a, _ in order))
    nxt = {a: b for a, b in zip(addrs, addrs[1:] + [h])}
    for a, n in order:
        if a in seen:
            continue
        seen[a] = n
        out[n] = (a, nxt[a] - a)
    return out
a, b = load(sys.argv[1]), load(sys.argv[2])
sa, sb = sizes(a), sizes(b)
mode = sys.argv[3] if len(sys.argv) > 3 else "diff"
if mode == "list":
    for n, (ad, sz) in sorted(sb.items(), key=lambda x: x[1][0]):
        print("%6d %5d %s%s" % (ad, sz, n, "" if n in a else "  *buffered only"))
else:
    for n in sorted(set(sa) | set(sb), key=lambda n: sb.get(n, sa.get(n, (0, 0)))[0]):
        x, y = sa.get(n, (None, 0))[1], sb.get(n, (None, 0))[1]
        if x != y:
            print("%6s %5d %5d %+5d %s" % (sb.get(n, (None,))[0], x, y, y - x, n))
