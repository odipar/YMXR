# Each lea/pea/jsr/bsr d16(pc) of a listing whose target is out of reach.
import sys, re
lst = sys.argv[1]
sym = {}
lines = open(lst).read().split('\n')
for line in lines:
    p = line.split()
    for i in range(0, len(p) - 2, 3):
        if p[i + 2] == 't' and len(p[i + 1]) == 16:
            try: sym.setdefault(p[i], int(p[i + 1], 16))
            except ValueError: pass
pat = re.compile(r'^\s*(?:\d+\s+)?([0-9A-F]{8})\s+[0-9A-Fx]+\s+[@-]?\s*(?:[\w.]+:)?\s*(lea|pea|move\.[bwl]|movea\.[wl]|cmpa\.l|adda\.[wl]|tst\.[bwl]|add\.[bwl]|cmp\.[bwl]|sub\.[bwl])\s+([\w.]+)(?:[-+][\w$]+)?\(pc\)')
bad = 0
for line in lines:
    m = pat.match(line)
    if not m: continue
    at, op, target = int(m.group(1), 16), m.group(2), m.group(3)
    if target not in sym: continue
    d = sym[target] - (at + 2)
    if not -32768 <= d <= 32767:
        bad += 1
        print(hex(at), op, target, d)
print(bad, "far")
