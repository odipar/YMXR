"""Every data read of a play call into the core's code, a vector or a
control register, by (routine, label read): usage explore.py frames tune..."""
import sys, bisect, collections
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/survey/tools')
from common import *
from unicorn import UC_HOOK_MEM_READ
cores = {}
def core(eff):
    k = t.needs(eff)
    if k not in cores:
        code, sym = t.build(t.switched([], defer=k[0], lookup=k[1]))
        labels = sorted((sym[n], n) for n in sym.text if not n.startswith('.'))
        cores[k] = (code, sym, labels, [a for a, _ in labels])
    return cores[k]
def lab(labels, addrs, off):
    k = bisect.bisect_right(addrs, off) - 1
    return '%s+%d' % (labels[k][1], off - labels[k][0]) if k >= 0 else hex(off)
for p in sys.argv[2:]:
    file, bound, tune = info(p)
    code, sym, labels, addrs = core(tune.effects)
    m = t.Machine(code, sym, bound)
    if m.call('init', a0=t.FILE, a1=t.WORK + 0x100) != 0:
        print(p, 'init -1'); continue
    st = dict(on=False)
    seen = collections.Counter()
    def rd(mu, access, address, size, value, data):
        if not st['on']:
            return
        pc = mu.reg_read(t.UC_M68K_REG_PC)
        if pc < t.CODE or pc >= t.CODE + len(code):
            return
        r = lab(labels, addrs, pc - t.CODE).split('+')[0]
        if t.CODE <= address < t.CODE + len(code):
            a = lab(labels, addrs, address - t.CODE)
            if a.startswith(r + '+'):
                return
            seen[(r, a)] += 1
        elif address in (0x110, 0x114, 0x120, 0x134, 0xFFFFFA19, 0xFFFFFA1B, 0xFFFFFA1D):
            seen[(r, hex(address))] += 1
    m.mu.hook_add(UC_HOOK_MEM_READ, rd)
    timers = t.Timers.of_machine(m, tune.effects, t.claims_of(m, t.WORK + 0x100, sym, tune.claim_list is not None))
    timers.apply(m.mfp)
    clocks = t.MFP_CLOCK / tune.rate
    for f in range(int(sys.argv[1])):
        st['on'] = True
        r = m.call('play', a0=t.WORK + 0x100)
        st['on'] = False
        if r == 0xFFFFFFFF:
            break
        timers.apply(m.mfp)
        for i in timers.due(clocks):
            m.interrupt(t.TIMER[i]['vector'])
            timers.apply(m.mfp)
    print('==', os.path.basename(p), format(tune.effects, '08b'))
    for (r, a), n in sorted(seen.items()):
        print('  %-28s %-34s %d' % (r, a, n))
