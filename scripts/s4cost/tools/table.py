"""table.py TAG...: over on average and at most per tune from the -split
logs logs/sp-TAG-{defer,x}{,-abs}.log, with the bounds F + 25% and F + 40%."""
import re, sys
C = "/private/tmp/claude-504/s/030295990810/scratchpad/s4cost/logs/"
def read(tag, abs_):
    out = {}
    for g in ("defer", "x"):
        for line in open(C + "sp-%s-%s%s.log" % (tag, g, abs_)):
            m = re.match(r"(\S+)\s+(\d+)\s+(\d+)\s+(\d+)\s+(\d+)\s+(\d+)\s+(\d+)\s+([\d.]+)%\s+([\d.]+)%", line)
            if m:
                pa, pm = int(m.group(2)), int(m.group(3))
                avg = float(m.group(8)) * pa / 100
                most = float(m.group(9)) * pm / 100
                out[m.group(1)[:22]] = (pa, pm, avg, most)
    return out
F = 398
tags = sys.argv[1:]
for abs_ in ("", "-abs"):
    runs = [read(t, abs_) for t in tags]
    print("PCREL" if not abs_ else "-abs")
    print("%-22s %13s %5s %13s %5s" % ("tune", "avg " + "/".join(tags), "bound", "most " + "/".join(tags), "bound"))
    for k in runs[0]:
        pa, pm = runs[0][k][:2]
        ba, bm = F + 0.25 * pa, F + 0.40 * pm
        av = "/".join("%d%s" % (r[k][2], "*" if r[k][2] > ba else "") for r in runs)
        mo = "/".join("%d%s" % (r[k][3], "*" if r[k][3] > bm else "") for r in runs)
        print("%-22s %13s %5d %13s %5d" % (k, av, ba, mo, bm))
