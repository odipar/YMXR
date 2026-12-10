import sys, os, re, time
sys.argv = ['x']
sys.path.insert(0, '/Users/rapido/git/YMXR-473/68k/test/emu')
import test_ymxr as t
t.DTX_WRITE = '/Users/rapido/git/DTX/bin/dtx-write'
from unicorn import UC_HOOK_CODE

import os as _o
ABS = _o.environ.get('ABS') == '1'
if ABS: t.PCREL = False
code, sym = t.build(t.switched(['-dYMXR_PCREL=0'] if ABS else [], lookup=True))
names = ['ymxr_lstart', 'ymxr_lkwindow', 'ymxr_lkind', 'ymxr_lwindow', 'ymxr_remap', 'ymxr_rmove',
         'ymxr_move', 'ymxr_lfill', 'ymxr_page', 'ymxr_runrow', 'ymxr_rlevel', 'ymxr_widereset',
         'ymxr_widestart', 'ymxr_fill', 'ymxr_kindof']
for e in range(4):
    for s in ('look', 'remap', 'rpage', 'rmiss', 'rid', 'rslow', 'rmk', 'square', 'one', 'place', 'wrow', 'tickat'):
        names.append('ymxr_tick%d_%s' % (e, s))
at = {t.CODE + sym[n]: n for n in names if n in sym}
missing = [n for n in names if n not in sym]
print('missing', missing[:8], file=sys.stderr)

def run(path, frames):
    work = '/private/tmp/claude-504/s/030295990810/scratchpad/s2b-design/work'
    os.makedirs(work, exist_ok=True)
    file, _ = t.convert(path, work)
    bound = t.bind(file, work)
    m = t.Machine(code, sym, bound)
    hits = {}
    def hook(mu, address, size, data):
        n = at.get(address)
        if n:
            hits[n] = hits.get(n, 0) + 1
    r = m.call('init', a0=t.FILE, a1=t.WORK + 0x100)
    assert r == 0, 'init %x' % r
    m.mu.hook_add(UC_HOOK_CODE, hook, begin=t.CODE, end=t.CODE + len(code))
    n = 0
    for n in range(frames):
        if m.call('play', a0=t.WORK + 0x100) == 0xFFFFFFFF:
            break
    agg = {}
    for k, v in hits.items():
        k2 = re.sub(r'ymxr_tick\d_', 'tick_', k)
        agg[k2] = agg.get(k2, 0) + v
    return n + 1, m.area, m.falls, agg

if __name__ == '__main__':
    for p in sys.argv_paths if hasattr(sys, 'argv_paths') else []:
        pass
