"""Where the two machines of forced.py differ after frame N: memory by
symbol, the vectors and the timers. Usage: memdiff.py N tune"""
import sys, os, bisect
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import forced
from forced import t
n, path = int(sys.argv[1]), sys.argv[2]
a = forced.run(path, False, n + 1)
b = forced.run(path, True, n + 1)
ma, mb, sym = a['_m'], b['_m'], a['_sym']
names = sorted((v, k) for k, v in sym.items() if isinstance(v, int))
for lo, hi, what in ((0, 0x1000, 'low'), (t.CODE, t.WORK, 'code+tune'), (t.WORK, t.WORK + 0x40000, 'work'), (0xFFFFFA00, 0xFFFFFA40, 'mfp')):
    x = bytes(ma.mu.mem_read(lo, hi - lo)); y = bytes(mb.mu.mem_read(lo, hi - lo))
    for i in range(len(x)):
        if x[i] != y[i]:
            at = lo + i
            label = ''
            if what == 'code+tune':
                k = bisect.bisect_right([v for v, _ in names], at - t.CODE) - 1
                label = '%s+%d' % (names[k][1], at - t.CODE - names[k][0]) if k >= 0 else ''
            if what == 'work':
                off = at - t.WORK - 0x100
                label = 'ws+%d' % off
            print('%s %06X %s A %02X B %02X' % (what, at, label, x[i], y[i]))
ta, tb = a['_timers'], b['_timers']
for k in ('mode', 'count', 'pending', 'phase', 'left'):
    if getattr(ta, k) != getattr(tb, k):
        print('timers', k, getattr(ta, k), getattr(tb, k))
if ma.regs != mb.regs or ma.select != mb.select:
    print('chip regs A', ma.regs, ma.select); print('chip regs B', mb.regs, mb.select)
