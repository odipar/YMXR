"""Spot and margin logs compared: cmp.py spots OLD NEW | cmp.py margins OLD NEW"""
import re, sys
kind, old, new = sys.argv[1:4]
if kind == 'spots':
    def read(p):
        out, name = [], None
        for line in open(p):
            if line.startswith('=='):
                name = line[3:].strip(); continue
            if 'warning:' in line:
                out.append((name, 'warn', line.split('warning:')[0].strip()[:30], line.split('warning:')[1].strip()[:40]))
                continue
            m = re.match(r'(\d+) tunes, (\d+) left out, (\d+) ticks.*?(\d+) values written.*?(\d+) syncs.*?follows (\d+) starts.*?(\d+) of\s+their ticks and (\d+) halts.*?(\d+) selects against', line)
            if m:
                rd = re.search(r'(\d+) reads of a select by the frame code(?:, (\d+) of)?', line)
                out.append((name, 'sum', m.groups(), rd.groups() if rd else None))
            elif name and line.strip() and 'left to pass 3b' not in line and 'timer schedule of effects' not in line:
                out.append((name, 'other', line.strip()[:160]))
        return out
    a, b = read(old), read(new)
    names = []
    for x in a + b:
        if x[0] not in names: names.append(x[0])
    for n in names:
        xa = [x for x in a if x[0] == n and x[1] == 'sum']
        xb = [x for x in b if x[0] == n and x[1] == 'sum']
        wb = [x[2] + ': ' + x[3] for x in b if x[0] == n and x[1] == 'warn']
        ob = [x[2] for x in b if x[0] == n and x[1] == 'other']
        sa = xa[0][2] if xa else None
        sb = xb[0][2] if xb else None
        same = sa is not None and sb is not None and sa[:5] == sb[:5]
        print('%-62s %s ticks %s -> %s, followed %s -> %s, reads %s' % (
            n[:62], 'same' if same else 'DIFF', sa and sa[2], sb and sb[2], sa and sa[5],
            sb and sb[5], xb[0][3] if xb else None))
        for w in wb: print('     warn', w)
        for o in ob: print('     OTHER', o)
else:
    def read(p):
        out, name = {}, None
        for line in open(p):
            if line.startswith('=='): name = line[3:].strip()
            m = re.match(r'frames (\d+) plain avg (\d+) most (\d+); both avg (\d+) most (\d+); model avg (\d+) most (\d+)', line)
            if m: out.setdefault(name, {})['f'] = m.groups()
            m = re.match(r'margin avg (-?\d+) most (-?\d+)', line)
            if m: out.setdefault(name, {})['m'] = m.groups()
        return out
    a, b = read(old), read(new)
    for k in a:
        fa, fb = a[k].get('f'), b.get(k, {}).get('f')
        ma, mb = a[k].get('m'), b.get(k, {}).get('m')
        print('%-24s margin %s -> %s  both avg/most %s/%s -> %s/%s  model avg/most %s/%s -> %s/%s' % (
            k, ma, mb, fa[3], fa[4], fb and fb[3], fb and fb[4], fa[5], fa[6], fb and fb[5], fb and fb[6]))
