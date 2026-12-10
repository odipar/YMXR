"""Margins before and after, per tune: table.py before.log after.log."""
import sys, re
def read(p):
    out, name = {}, None
    for l in open(p):
        if l.startswith('=='): name = l.split()[1]
        elif l.startswith('frames'):
            mod = re.search(r'model avg (\d+) most (\d+)', l).groups()
        elif l.startswith('margin'):
            m = re.findall(r'-?\d+', l)
            out[name] = (m[0], m[1], mod[0], m[4])
        elif l.startswith('model by routine'):
            out[name + '/r'] = l.split()[3:]
    return out
a, b = read(sys.argv[1]), read(sys.argv[2])
print('%-15s %13s %13s %11s %7s' % ('tune', 'avg b>a', 'most b>a', 'model b>a', 'budget'))
for k in a:
    if k.endswith('/r') or k not in b: continue
    x, y = a[k], b[k]
    print('%-15s %6s>%-6s %6s>%-6s %5s>%-5s %7s' % (k, x[0], y[0], x[1], y[1], x[2], y[2], y[3]))
