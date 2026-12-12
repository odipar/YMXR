"""The wrong reads past the rig's 3,000 frames: each tune played to the
end of its first pass and one more pass of its loop."""
import sys
sys.path.insert(0, '.')
import rigtune
from plain import Plain
from fol import Follow
from cmpfol import read_dump
from masks import linked

for path in sys.argv[1:]:
    head, lines, wrong, pcs = read_dump(path)
    tune = rigtune.tune_of(path[:-len('.reads')] + '.tune')
    mapped = head.get('map', 1)
    defers = head.get('defer', 1 if tune.effects & 0x10 else 0)
    p = Plain(tune, head['L'])
    fo = Follow(tune, head['L'], mapped, defers, *linked(tune), plain=p)
    frames = tune.R + (tune.R - tune.RR)
    reads = 0
    out = []
    for f in range(max(3000, frames)):
        if f >= tune.R == tune.RR:
            row, rowno = None, None
        else:
            rowno = f if f < tune.R else tune.RR + (f - tune.R) % (tune.R - tune.RR)
            row = tune.rows[rowno]
        fo.frame(f, rowno, row, p.switches)
        for e in range(4):
            first = fo.first[e]
            if p.claimed(e) and first not in (None, 'w'):
                reads += 1
                if bool(first & 7) != bool(p.timers.mode[e]):
                    out.append((f, e))
        p.frame()
    past = [x for x in out if x[0] >= 3000]
    print('%-46s R %6d RR %6d frames %6d reads %6d wrong %d past 3000 %d' % (
        path.split('/')[-1][:46], tune.R, tune.RR, max(3000, frames), reads, len(out), len(past)))
