import sys, os, re
sys.argv = ['x']
sys.path.insert(0, '/Users/rapido/git/YMXR-473/68k/test/emu')
import test_ymxr as t
t.DTX_WRITE = '/Users/rapido/git/DTX/bin/dtx-write'
sys.path.insert(0, os.path.join(t.DTX_REPO, '68k', 'test', 'emu'))
import test_dtx
t.with_movep(test_dtx)
from unicorn import UC_HOOK_CODE
ABS = os.environ.get('ABS') == '1'
if ABS:
    t.PCREL = False
code, sym = t.build(t.switched(['-dYMXR_PCREL=0'] if ABS else [], lookup=True))
look = {t.CODE + sym[n] for n in sym if re.match(r'ymxr_tick\d_(look|remap)$', n)}
def run(path, frames):
    work = os.environ['TMPDIR']
    file, _ = t.convert(path, work)
    bound = t.bind(file, work)
    m = t.Machine(code, sym, bound)
    assert m.call('init', a0=t.FILE, a1=t.WORK + 0x100) == 0
    c = t.CyclesOn(test_dtx); c.attach(m)
    hit = [0]
    def hook(mu, a, s, d): hit[0] += 1
    for a in look:
        m.mu.hook_add(UC_HOOK_CODE, hook, begin=a, end=a)
    costs, lk = [], []
    for f in range(frames):
        c._settle(None); b = c.cycles; hit[0] = 0
        r = m.call('play', a0=t.WORK + 0x100)
        c._settle(None)
        if r == 0xFFFFFFFF: break
        costs.append(c.cycles - b)
        if hit[0]: lk.append(c.cycles - b)
    n = len(costs)
    print('%-28s frames %5d plain avg %6.0f most %6d | lookup frames %4d avg %6.0f most %6d' % (
        os.path.basename(path)[:28], n, sum(costs)/n, max(costs), len(lk), sum(lk)/max(1,len(lk)), max(lk or [0])))
for p in sys.argv_[1:] if False else []:
    pass
