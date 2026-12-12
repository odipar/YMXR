"""padreach.py listing [limit]: every pc-relative word reference to a
global symbol in an rmac listing (bsr.w, bra.w, bcc.w and dbcc; rmac
wraps a d16(pc) of lea and pea without an error, harmless to a field)
whose span contains the end of a piece, and whose distance plus the
build's pad of 512 bytes is past 32,767. Prints them and the nearest
reference to the limit."""
import re, sys
lst = open(sys.argv[1]).read().splitlines()
limit = int(sys.argv[2]) if len(sys.argv) > 2 else 32255
sym = {}
for line in lst:
    p = line.split()
    for i in range(0, len(p) - 2, 3):
        if p[i + 2] in ('t', 'a') and len(p[i + 1]) == 16:
            try:
                sym.setdefault(p[i], int(p[i + 1], 16))
            except ValueError:
                pass
ends = sorted(v for k, v in sym.items() if k.startswith('ymxr_e_'))
ref = re.compile(r'\s*\d*\s+([0-9A-F]{8})\s+[0-9A-Fx]+\s.*?'
                 r'(?:\b(?:bsr|bra|b[a-z]{2}|db[a-z]{1,2})(?:\.w)?\s+(?:d\d,)?(ymxr_\w+)\b'
                 r')')
bad = 0; worst = (0, '')
for line in lst:
    m = ref.match(line)
    if not m:
        continue
    at = int(m.group(1), 16) + 2
    name = m.group(2)
    if name not in sym:
        continue
    lo, hi = sorted((at, sym[name]))
    if not any(lo <= e < hi for e in ends):
        continue
    d = hi - lo
    if d > worst[0]:
        worst = (d, line.strip()[:100])
    if d > limit:
        print("%d past %d: %s" % (d, limit, line.strip()[:100]))
        bad += 1
print("padfar %d, nearest %d: %s" % (bad, worst[0], worst[1]))
