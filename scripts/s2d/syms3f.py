"""Offsets of the copy parts in the cores: plain and buffered map, PCREL and -abs."""
import sys
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s2d/tools')
from common3f import *
for buf in (0, 1):
    for abs_ in (0, 1):
        defs = (['-dYMXR_PCREL=0'] if abs_ else []) + (['-dYMXR_BUFFERED=1'] if buf else [])
        code, sym = t.build(t.switched(defs, lookup=True))
        base = sym.get('ymxr_base', 0)
        out = ['buf' if buf else 'plain', 'abs' if abs_ else 'pcrel', 'len %d' % len(code)]
        for n in ('ymxr_fv', 'ymxr_cx0', 'ymxr_cx3', 'ymxr_cxon', 'ymxr_csome', 'ymxr_copystart',
                  'ymxr_scopy', 'ymxr_sfirst', 'ymxr_pfirst', 'ymxr_pss', 'ymxr_pws', 'ymxr_pw0',
                  'FRAME_MAX', 'FX_LONGEST', 'FV_STRIDE', 'CX_SIZE', 'TWS_W4', 'TWS_W5', 'FX_SIZE',
                  'FX_SHAPE', 'FX_FIRST', 'FX_FIRST2', 'FX_FIRST3', 'WS_FX', 'FX_SELECT', 'FX_ROWS'):
            if n in sym:
                v = sym[n]
                out.append('%s=%d' % (n, v - base if n.startswith('ymxr') else v))
        print(' '.join(out))
