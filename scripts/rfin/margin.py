"""margin.py listing: the 5 pc-relative references to global symbols
nearest the reach of a displacement, a line each with its distance."""
import re, sys
lst = open(sys.argv[1]).read().splitlines()
sym = {}
for line in lst:
    p = line.split()
    for i in range(0, len(p) - 2, 3):
        if p[i + 2] in ('t', 'a') and len(p[i + 1]) == 16:
            try:
                sym.setdefault(p[i], int(p[i + 1], 16))
            except ValueError:
                pass
far = []
for line in lst:
    m = re.match(r'\s*\d*\s+([0-9A-F]{8})\s+[0-9A-Fx]+\s.*?\s([A-Za-z_][\w]*)([-+][^\s,]*?)?\(pc\)', line)
    if not m:
        continue
    at, name = int(m.group(1), 16), m.group(2)
    if name in sym:
        far.append((abs(sym[name] - at), name, at))
far.sort(reverse=True)
for d, name, at in far[:5]:
    print("%d %s at %06x" % (d, name, at))
if "ymxr_pws" in sym and "ymxr_pw" in sym:
    print("%d ymxr_pws-ymxr_pw" % (sym["ymxr_pws"] - sym["ymxr_pw"]))
