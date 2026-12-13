"""imm.py listing: each assembled word instruction whose immediate is a
difference of labels outside -32,768 to 32,767, a line each, then a
count and the largest such immediate. adda.w sign-extends its immediate,
and the link reads a word immediate as signed."""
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
bad, top, topat = 0, 0, ""
for line in lst:
    m = re.match(r'\s*\d*\s+([0-9A-F]{8})\s+[0-9A-Fx]+\s.*?\b\w+\.w\s+#([^,;\s]+)', line)
    if not m:
        continue
    expr = m.group(2)
    names = re.findall(r'[A-Za-z_]\w*', expr)
    if sum(1 for n in names if n.startswith('ymxr_') and n in sym) < 2:
        continue
    try:
        e = re.sub(r'\$([0-9A-Fa-f]+)', r'0x\1', expr)
        v = eval(re.sub(r'[A-Za-z_]\w*', lambda n: str(sym[n.group(0)]), e))
    except Exception:
        continue
    if abs(v) > abs(top):
        top, topat = v, expr
    if v > 32767 or v < -32768:
        print("%s #%s: %d" % (m.group(1), expr, v))
        bad += 1
print("imm %d, largest %d #%s" % (bad, top, topat))
