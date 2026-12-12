import sys
sys.path.insert(0, '.')
import rigtune
from cmpfol import read_dump
path = sys.argv[1]; frames = int(sys.argv[2]); effects = [int(x) for x in sys.argv[3:]] or [0,1,2,3]
head, lines, wrong, pcs = read_dump(path)
tu = rigtune.tune_of(path[:-len('.reads')] + '.tune')
print('R', tu.R, 'RR', tu.RR, 'effects', hex(tu.effects), 'cuts', tu.cuts, 'early?')
print('sources', [(s[1], s[2], len(s[3]) if s[3] else None) if s else None for s in tu.sources], 'counted', tu.counted)
for f in range(frames):
    r = tu.rows[f if f < tu.R else tu.RR + (f - tu.R) % max(1, tu.R - tu.RR)] if not (f >= tu.R == tu.RR) else None
    for e in effects:
        x = lines.get((f, e))
        if not x: continue
        cols = r[14+4*e:18+4*e] if r else []
        extra = ''
        if r and tu.mapping_at is not None: extra += ' M%02X' % r[tu.mapping_at+e]
        if r and tu.cut_at is not None: extra += ' X%02X' % r[tu.cut_at+e]
        print('%3d e%d row %s%s | mode %d sel %d mark %02X loose %d first %s %s' % (f, e, ' '.join('%02X' % c for c in cols), extra, x['mode'], x['sel'], x['mark'], x['loose'], x['first'], pcs.get(x['pc'], '')))
