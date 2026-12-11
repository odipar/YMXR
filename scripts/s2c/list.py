"""The tunes with a cut (effects bit 6): the kit's, cut_cases', the map
fixtures' and the no-defer twins of those that defer. One line a tune:
effects byte, deferred, path."""
import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import *
kit = os.path.join(TREE, 'doc', 'conformance', 'tunes')
paths = [os.path.join(kit, n) for n in sorted(os.listdir(kit)) if n.endswith('.ymxr')]
paths += [at for _, at, _ in t.cut_cases()]
paths += [at for _, at, _ in t.mapped_tunes()]
seen = set()
for p in paths:
    if p in seen:
        continue
    seen.add(p)
    try:
        r = info(p)
    except Exception as e:
        print('error', repr(e)[:80], p); continue
    if r is None:
        continue
    tune = r[2]
    if tune.effects & 0x40:
        tw = ''
        if tune.effects & 0x10:
            tw = t.undeferred(p, WORK)
        print('%02X %s %s' % (tune.effects, p, tw), flush=True)
