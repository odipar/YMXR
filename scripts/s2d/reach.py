"""Offsets of ymxr_fv and the CX handlers from the core's first byte in the
buffered map cores with the deferred start, against the 32,767 of d16(a4)."""
import sys
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s2d/tools')
from common import *
for abs_ in (0, 1):
    defs = (['-dYMXR_PCREL=0'] if abs_ else [])
    code, sym = t.build(t.switched(defs, defer=True, lookup=True))
    print('plain defer', 'abs' if abs_ else 'pcrel', 'len', len(code), 'fv', sym['ymxr_fv'] - sym['ymxr_base'],
          'cx3 end', sym['ymxr_cxon'] - sym['ymxr_base'])
