"""The plain core's cycles in the deferred start's routines, per frame,
on tunes under the rig's Timers: usage armcost.py tune..."""
import sys, json, os
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s4/dfr')
from exact import *
sys.path.insert(0, os.path.join(os.environ['DTX_REPO'], '68k', 'test', 'emu'))
import test_dtx
t.with_movep(test_dtx)

NAMES = ('ymxr_arm', 'ymxr_pend', 'ymxr_take')

def run(path):
    file, bound, tune = info(path)
    code, sym, labels, addrs, heads = core(tune.effects)
    m = t.Machine(code, sym, bound)
    if m.call('init', a0=t.FILE, a1=t.WORK + 0x100) != 0:
        return None
    starts = sorted(sym[n] for n in sym.text if not n.startswith('.'))
    regions = {}
    for n in NAMES:
        a = sym[n]
        nxt = min(x for x in starts if x > a)
        regions[n] = (t.CODE + a, t.CODE + nxt)
    c = t.CyclesOn(test_dtx)
    c.attach(m, regions=regions)
    L = t.MFP_CLOCK / tune.rate
    timers = t.Timers.of_machine(m, tune.effects, t.claims_of(
        m, t.WORK + 0x100, sym, tune.claim_list is not None))
    timers.apply(m.mfp)
    frames = tune.R + (tune.R - tune.RR) + 2
    out = []
    for f in range(frames):
        before = dict(c.spent)
        c0 = c.counter.cycles
        if m.call('play', a0=t.WORK + 0x100) == 0xFFFFFFFF:
            break
        c._settle(0)
        total = c.counter.cycles - c0
        spent = {n: c.spent[n] - before[n] for n in NAMES}
        timers.apply(m.mfp)
        out.append((f, total, spent))
        for k in timers.due(L):
            m.interrupt(t.TIMER[k]['vector'])
            timers.apply(m.mfp)
    return out

for p in sys.argv[1:]:
    out = run(p)
    tot = [x[1] for x in out]
    rows = [x for x in out if any(x[2].values())]
    print(json.dumps(dict(name=os.path.basename(p), frames=len(out), mean=round(sum(tot) / len(tot)),
                          most=max(tot), least=min(tot), all=tot, frames_in=[(f, tt, {k: v for k, v in s.items() if v}) for f, tt, s in rows][:40])),
          flush=True)
