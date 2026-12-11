"""Cycles a frame spends in each frame-time routine of cuts and copy from
frame on the plain map core, ticks fired; usage: cost.py frames tune..."""
import sys, re, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import *
from unicorn import UC_HOOK_CODE
sys.path.insert(0, os.path.join(t.DTX_REPO, '68k', 'test', 'emu'))
import test_dtx
t.with_movep(test_dtx)
ABS = os.environ.get('ABS') == '1'
defs = ['-dYMXR_PCREL=0'] if ABS else []
code, sym = t.build(t.switched(defs, lookup=True))
texts = sorted((sym[n], n) for n in sym.text if not n.startswith('.'))
NAMES = ['ymxr_recut', 'ymxr_kone', 'ymxr_kstartr', 'ymxr_xreset', 'ymxr_xput', 'ymxr_xcut', 'ymxr_xrows',
         'ymxr_xhead', 'ymxr_xpass', 'ymxr_xfill', 'ymxr_xpage', 'ymxr_runrow', 'ymxr_rem', 'ymxr_kindof',
         'ymxr_widereset', 'ymxr_page', 'ymxr_lfill', 'ymxr_cregs', 'ymxr_cread', 'ymxr_csteps',
         'ymxr_cxon', 'ymxr_csome', 'ymxr_copystart', 'ymxr_copywide', 'ymxr_copylook', 'ymxr_scopy',
         'ymxr_skregs', 'ymxr_sfirst', 'ymxr_ssel', 'ymxr_ssync', 'ymxr_syncwide', 'ymxr_lstart',
         'ymxr_widestart', 'ymxr_cbit']
regions = {}
for i, (a, n) in enumerate(texts):
    if n in NAMES:
        nxt = next((b for b, m in texts[i + 1:] if b > a), a + 2)
        regions[n] = (t.CODE + a, t.CODE + nxt)
regions['ksteps'] = (t.CODE + sym['ymxr_csteps'], t.CODE + sym['ymxr_copysites'])
regions['ymxr_csteps'] = regions['ksteps']
if 'ymxr_treads' in sym:
    regions['tsteps'] = (t.CODE + sym['ymxr_skregs'], t.CODE + sym['ymxr_treads'])
    regions['ymxr_skregs'] = regions['tsteps']
regions['regs'] = (t.CODE + sym['ymxr_regs'], t.CODE + sym['ymxr_played'])
# the CX handlers as one region (ticks), split from ymxr_cxon
if 'ymxr_cx0' in sym:
    regions['cx-handlers'] = (t.CODE + sym['ymxr_cx0'], t.CODE + sym['ymxr_cxon'])

def run(path, frames):
    file, _ = t.convert(path, WORK)
    bound = t.bind(file, WORK)
    tune = t.Tune(bound, WORK)
    m = t.Machine(code, sym, bound)
    assert m.call('init', a0=t.FILE, a1=t.WORK + 0x100) == 0
    c = t.CyclesOn(test_dtx); c.attach(m, regions=regions)
    calls = {}
    ent = {regions[n][0]: n for n in regions}
    def hook(mu, address, size, data):
        n = ent.get(address)
        if n:
            calls[n] = calls.get(n, 0) + 1
    for a in ent:
        m.mu.hook_add(UC_HOOK_CODE, hook, begin=a, end=a)
    timers = t.Timers.of_machine(m, tune.effects, t.claims_of(m, t.WORK + 0x100, sym,
                                                             tune.claim_list is not None))
    timers.apply(m.mfp)
    clocks = t.MFP_CLOCK / tune.rate
    costs = []
    tickspent = {}
    for f in range(frames):
        c._settle(None); b = c.cycles
        before = dict(c.spent)
        r = m.call('play', a0=t.WORK + 0x100)
        c._settle(None)
        if r == 0xFFFFFFFF:
            break
        costs.append(c.cycles - b)
        timers.apply(m.mfp)
        for i in timers.due(clocks):
            m.interrupt(t.TIMER[i]['vector'])
            timers.apply(m.mfp)
    return costs, calls, c.spent

if __name__ == '__main__':
    frames = int(sys.argv[1])
    for p in sys.argv[2:]:
        costs, calls, spent = run(p, frames)
        n = len(costs)
        print('%s: frames %d plain avg %.0f most %d' % (os.path.basename(p)[:50], n,
              sum(costs) / max(1, n), max(costs or [0])))
        print('   ', ' '.join('%s=%dx%.0f' % (k[5:] if k.startswith('ymxr_') else k, calls.get(k, 0), spent[k] / max(1, calls.get(k, 0)))
                              for k in sorted(spent) if spent[k] and k.startswith('ymxr_')))
        print('    per frame:', ' '.join('%s=%.0f' % (k, spent[k] / max(1, n)) for k in sorted(spent) if not k.startswith('ymxr_') and spent[k]))
