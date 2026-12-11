"""reach.py listing: every pc-relative reference to a global symbol in an
rmac listing whose symbol is more than 32,766 bytes from the instruction,
which rmac assembles without an error for lea and pea."""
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
bad = 0
for line in lst:
    m = re.match(r'\s*\d*\s+([0-9A-F]{8})\s+[0-9A-Fx]+\s.*?\s([A-Za-z_][\w]*)([-+][^\s,]*?)?\(pc\)', line)
    if not m:
        continue
    at, name = int(m.group(1), 16), m.group(2)
    if name not in sym:
        continue
    if abs(sym[name] - at) > 32760:
        print("%06x -> %s %06x: %s" % (at, name, sym[name], line.strip()[:110]))
        bad += 1
print("far", bad)
