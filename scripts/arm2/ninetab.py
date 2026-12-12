# ninetab.py BASE PATCH: the fix tunes' figures of two nine.sh logs side
# by side as a markdown table: over at most and on average with bounds.
import re, sys
def read(f):
    r = {}
    for l in open(f):
        m = re.match(r"(\S+)\.ymxr G \d+: \d+ frames, over at most (\d+) \(the plain call at most \d+, bound (\d+)\), over on average (\d+) \(bound (\d+)\)", l)
        if m:
            r[m.group(1)] = tuple(int(x) for x in m.group(2, 3, 4, 5))
    return r
a, b = read(sys.argv[1]), read(sys.argv[2])
print("| tune | most c0bc70a | most patch | bound | average c0bc70a | average patch | bound |")
print("|---|--:|--:|--:|--:|--:|--:|")
f = lambda n: "{:,}".format(n)
for t in a:
    x, y = a[t], b.get(t)
    if not y: continue
    print("| %s | %s | %s | %s | %s | %s | %s |" % (t[:34], f(x[0]), f(y[0]), f(y[1]), f(x[2]), f(y[2]), f(y[3])))
