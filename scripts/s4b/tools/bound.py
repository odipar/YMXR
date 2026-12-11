"""bound.py log...: each -split row against decision 2's bound, F 398:
the cycles over the plain call on average and at most, against F + 25%
and F + 40% of the plain call's."""
import sys, re
F = 398
for path in sys.argv[1:]:
    print("==", path)
    for line in open(path):
        m = re.match(r'(\S.{0,34}?)\s+(\d+)\s+(\d+)\s+(\d+)\s+(\d+)\s+(\d+)\s+(\d+)\s+(-?[\d.]+)%\s+(-?[\d.]+)%', line)
        if not m:
            continue
        name = m.group(1).strip()
        pa, pm = int(m.group(2)), int(m.group(3))
        oa, om = float(m.group(8)) * pa / 100, float(m.group(9)) * pm / 100
        ba, bm = F + 0.25 * pa, F + 0.40 * pm
        print("%-36s avg %5d of %5d %s  most %5d of %5d %s" % (name, oa, ba, "ok  " if oa <= ba else "PAST",
                                                            om, bm, "ok" if om <= bm else "PAST"))
