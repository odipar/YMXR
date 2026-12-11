"""FRAME_MAX and FX_RECUT of the buffered map core, PCREL and -abs, out of
the copy's symbols: python3 fmax.py"""
import sys, os
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/rplay-tools')
os.environ['MAP'] = '1'
from common import *
for defs in ([], ['-dYMXR_PCREL=0']):
    code, sym = t.build(defs + [t.MAP_ON, t.BUF_ON])
    print(defs or 'PCREL', {k: sym.get(k) for k in ('FRAME_MAX', 'FX_RECUT', 'FX_LONGEST', 'FX_REMAP', 'FX_COPY')})
