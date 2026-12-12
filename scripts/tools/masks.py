"""The wrong reads of each dump with the masks of the core linked for the
tune against those of the unlinked core: masks.py dump.reads..."""
import sys
sys.path.insert(0, '.')
import rigtune
from plain import Plain, EFFECT
from fol import Follow
from cmpfol import read_dump


def sets(tune, c, bits):
    return c is not None and any(r[c] & 0x80 and r[c] & bits == bits for r in tune.rows)


def linked(tune):
    kmap = kcut = kdefer = 0
    for i in range(4):
        if not tune.effects & 1 << i:
            continue
        cuts = tune.cut_at is not None and tune.effects & 0x40 and sets(tune, tune.cut_at + i, 0)
        if cuts:
            kcut |= 1 << i
            kmap |= 1 << i
        if tune.effects & 0x20 and tune.mapping_at is not None and sets(tune, tune.mapping_at + i, 0):
            kmap |= 1 << i
        if tune.effects & 0x10 and sets(tune, EFFECT + 4 * i + 2, 0x08):
            kdefer |= 1 << i
    return kmap, kcut, kdefer


def wrongs(tune, head, masks):
    mapped = head.get('map', 1)
    defers = head.get('defer', 1 if tune.effects & 0x10 else 0)
    p = Plain(tune, head['L'])
    fo = Follow(tune, head['L'], mapped, defers, *masks, plain=p)
    out = []
    for f in range(head['frames']):
        if f >= tune.R == tune.RR:
            row, rowno = None, None
        else:
            rowno = f if f < tune.R else tune.RR + (f - tune.R) % (tune.R - tune.RR)
            row = tune.rows[rowno]
        fo.frame(f, rowno, row, p.switches)
        for e in range(4):
            first = fo.first[e]
            if p.claimed(e) and first not in (None, 'w') and bool(first & 7) != bool(p.timers.mode[e]):
                out.append((f, e))
        p.frame()
    return out


if __name__ == '__main__':
    for path in sys.argv[1:]:
        head, lines, wrong, pcs = read_dump(path)
        tune = rigtune.tune_of(path[:-len('.reads')] + '.tune')
        masks = linked(tune)
        a = wrongs(tune, head, (0xF, 0xF, 0xF))
        b = wrongs(tune, head, masks)
        print('%-46s masks %X %X %X: unlinked %d linked %d %s' % (
            path.split('/')[-1][:46], masks[0], masks[1], masks[2], len(a), len(b),
            'same' if a == b else 'DIFFER'))
