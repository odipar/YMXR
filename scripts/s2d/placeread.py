"""Each read of a handler's place operand during a play call (a code label
with a digit and _row, _ptr or _place, as exact.py classifies it), on the
plain map core with the ticks fired: whether the same play call wrote that
byte before the read. usage: placeread.py frames tune..."""
import sys, os, bisect, re, collections
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s2d/tools')
import fv
from fv import t, code, sym, labels, D
from unicorn import UC_HOOK_MEM_READ, UC_HOOK_MEM_WRITE, UC_HOOK_CODE
glob = sorted((sym[n], n) for n in sym.text if not n.startswith('.'))
addrs = [a for a, _ in glob]
def label(off):
    k = bisect.bisect_right(addrs, off) - 1
    return glob[k][1] if k >= 0 else '?'
DIG = re.compile(r'^ymxr_[a-z]+(\d)_')
for p in sys.argv[2:]:
    file, _ = t.convert(p, fv.WORK)
    bound = t.bind(file, fv.WORK); tune = t.Tune(bound, fv.WORK)
    m = t.Machine(code, sym, bound); ws = t.WORK + 0x100
    assert m.call('init', a0=t.FILE, a1=ws) == 0
    st = dict(on=False, pc=0); wrote = set(); out = collections.Counter()
    def pc(mu, address, size, data):
        st['pc'] = address
    m.mu.hook_add(UC_HOOK_CODE, pc)
    def wr(mu, access, address, size, value, data):
        if st['on']:
            wrote.update(range(address, address + size))
    def rd(mu, access, address, size, value, data):
        if not st['on'] or not (t.CODE <= address < t.CODE + len(code)):
            return
        ln = label(address - t.CODE); rn = label(st['pc'] - t.CODE)
        if ln == rn or not (DIG.match(ln) and re.search(r'(_row|_ptr|_place)', ln)):
            return
        own = all(a in wrote for a in range(address, address + size))
        out[(rn, 'written this frame' if own else 'from before')] += 1
    m.mu.hook_add(UC_HOOK_MEM_WRITE, wr); m.mu.hook_add(UC_HOOK_MEM_READ, rd)
    timers = t.Timers.of_machine(m, tune.effects, t.claims_of(m, ws, sym, tune.claim_list is not None))
    timers.apply(m.mfp)
    for f in range(int(sys.argv[1])):
        wrote.clear(); st['on'] = True
        r = m.call('play', a0=ws); st['on'] = False
        if r == 0xFFFFFFFF:
            break
        timers.apply(m.mfp)
        for i in timers.due(t.MFP_CLOCK / tune.rate):
            m.interrupt(t.TIMER[i]['vector']); timers.apply(m.mfp)
    print(os.path.basename(p)[:44], dict(out), flush=True)
