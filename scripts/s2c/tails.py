import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import *
for defs in ([], ['-dYMXR_PCREL=0']):
    p = t.build(defs + [t.MAP_ON]); b = t.build(defs + [t.MAP_ON, t.BUF_ON])
    tails = [len(c) - s['ymxr_handlers'] for c, s in (p, b)]
    sb = b[1]
    order = sorted((sb[n], n) for n in ('ymxr_handlers', 'ymxr_recut', 'ymxr_kone', 'ymxr_xreset', 'ymxr_mfol', 'ymxr_pw', 'ymxr_bring') if n in sb)
    print(defs, 'plain', len(p[0]), 'buffered', len(b[0]), 'tails', tails, 'room', tails[0] - tails[1])
    print('  buffered order', [(n, a) for a, n in order], 'FRAME_MAX', t.equate('FRAME_MAX', sb) if hasattr(t, 'equate') else None)
