# t1tab.py FORM: target 1's tables out of the nine.sh logs, FORM "" or
# "map": over at most at G 512 and G 0, c0bc70a and the patch, and over
# on average at G 512.
import re, sys
form = sys.argv[1] if len(sys.argv) > 1 else ""
def read(f):
    r = {}
    for l in open("logs/" + f + ".log"):
        m = re.match(r"(\S+)\.ymxr G \d+: \d+ frames, over at most (\d+) \(the plain call at most \d+, bound (\d+)\), over on average (\d+) \(bound (\d+)\)", l)
        if m:
            r[m.group(1)] = tuple(int(x) for x in m.group(2, 3, 4, 5))
    return r
b5, p5 = read("nine-base300-512" + form), read("nine-e4-512" + form)
b0, p0 = read("nine-base300-0" + form), read("nine-fin-0" + form)
f = lambda n: "{:,}".format(n)
print("| tune | bound | c0bc70a G 512 | patch G 512 | c0bc70a G 0 | patch G 0 |")
print("|---|--:|--:|--:|--:|--:|")
for t in b5:
    print("| %s | %s | %s | %s | %s | %s |" % (t[:34], f(p5[t][1]), f(b5[t][0]), f(p5[t][0]), f(b0[t][0]), f(p0[t][0])))
print()
print("| tune | bound | c0bc70a G 512 | patch G 512 | c0bc70a G 0 | patch G 0 |")
print("|---|--:|--:|--:|--:|--:|")
for t in b5:
    print("| %s | %s | %s | %s | %s | %s |" % (t[:34], f(p5[t][3]), f(b5[t][2]), f(p5[t][2]), f(b0[t][2]), f(p0[t][2])))
