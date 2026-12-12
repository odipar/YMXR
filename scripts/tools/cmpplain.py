"""The plain model's timer mode before each play call against the rig's
dump: cmpplain.py dump.reads..."""
import sys
sys.path.insert(0, '.')
import rigtune
from plain import Plain

def read_dump(path):
    head, lines, wrong = None, [], []
    for line in open(path):
        w = line.split()
        if not w:
            continue
        if w[0] == 'L':
            head = dict(zip(w[0::2], map(int, w[1::2])))
        elif w[0] == 'wrong':
            wrong = [tuple(map(int, x.split(':'))) for x in w[1:]]
        elif w[0] == 'pc':
            pass
        else:
            f, e, claimed, mode, sel, loose = map(int, w[:6])
            lines.append(dict(f=f, e=e, claimed=claimed, mode=mode, sel=sel, loose=loose,
                              mark=int(w[6], 16), first=w[7], pc=w[8]))
    return head, lines, wrong

for path in sys.argv[1:]:
    head, lines, wrong = read_dump(path)
    tune = rigtune.tune_of(path[:-len('.reads')] + '.tune')
    p = Plain(tune, head['L'])
    by = {}
    for x in lines:
        by.setdefault(x['f'], []).append(x)
    bad = 0
    for f in range(head['frames']):
        for x in by.get(f, []):
            e = x['e']
            m = p.timers.mode[e]
            if (m != x['mode'] and x['claimed']) or int(p.claimed(e)) != x['claimed']:
                bad += 1
                if bad <= 5:
                    print('  %s frame %d effect %d: mode %d claimed %d, the rig %d %d' % (
                        path.split('/')[-1], f, e, m, p.claimed(e), x['mode'], x['claimed']))
        p.frame()
    print('%-50s %d lines, %d differ' % (path.split('/')[-1], len(lines), bad))
