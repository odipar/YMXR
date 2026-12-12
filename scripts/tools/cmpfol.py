"""The prototype's head and first accesses against the rig's dumps:
cmpfol.py [-v N] dump.reads..."""
import sys
sys.path.insert(0, '.')
import rigtune
from plain import Plain
from fol import Follow, RECUTS

def read_dump(path):
    head, lines, wrong, pcs = None, {}, [], {}
    for line in open(path):
        w = line.split()
        if not w:
            continue
        if w[0] == 'L':
            head = dict(zip(w[0::2], map(int, w[1::2])))
        elif w[0] == 'wrong':
            wrong = [tuple(map(int, x.split(':'))) for x in w[1:]]
        elif w[0] == 'pc':
            pcs[w[1]] = w[2]
        else:
            f, e, claimed, mode, sel, loose = map(int, w[:6])
            lines[(f, e)] = dict(claimed=claimed, mode=mode, sel=sel, loose=loose,
                                 mark=int(w[6], 16), first=w[7], pc=w[8])
    return head, lines, wrong, pcs

def main():
    verbose = 5
    args = sys.argv[1:]
    if args[0] == '-v':
        verbose = int(args[1]); args = args[2:]
    total = [0, 0, 0, 0]
    for path in args:
        head, lines, wrong, pcs = read_dump(path)
        tune = rigtune.tune_of(path[:-len('.reads')] + '.tune')
        mapped = head.get('map', 1)
        defers = head.get('defer', 1 if tune.effects & 0x10 else 0)
        p = Plain(tune, head['L'])
        fo = Follow(tune, head['L'], mapped, defers, plain=p)
        bad = [0, 0, 0]
        mywrong = []
        shown = 0
        for f in range(head['frames']):
            if f >= tune.R == tune.RR:
                row, rowno = None, None
            else:
                rowno = f if f < tune.R else tune.RR + (f - tune.R) % (tune.R - tune.RR)
                row = tune.rows[rowno]
            hd = fo.frame(f, rowno, row, p.switches)
            for e in range(4):
                x = lines.get((f, e))
                if x is None:
                    continue
                sel, mark = hd[e]
                mk = mark & 0xFF
                first = fo.first[e]
                fs = '-' if first is None else ('w' if first == 'w' else str(first))
                what = []
                if sel != x['sel']:
                    bad[0] += 1; what.append('sel %d/%d' % (sel, x['sel']))
                if mk != x['mark']:
                    bad[1] += 1; what.append('mark %02X/%02X' % (mk, x['mark']))
                if fs != x['first']:
                    bad[2] += 1; what.append('first %s/%s at %s' % (fs, x['first'], pcs.get(x['pc'], x['pc'])))
                if what and shown < verbose:
                    shown += 1
                    print('   frame %d effect %d: %s' % (f, e, ', '.join(what)))
                if p.claimed(e) and first not in (None, 'w') and bool(first & 7) != bool(p.timers.mode[e]):
                    mywrong.append((f, e))
            p.frame()
        same = 'same' if mywrong == wrong else 'DIFFER %d/%d' % (len(mywrong), len(wrong))
        print('%-46s %6d: sel %d mark %d first %d; wrong %s' % (path.split('/')[-1][:46], len(lines), bad[0], bad[1], bad[2], same))

if __name__ == '__main__':
    main()
