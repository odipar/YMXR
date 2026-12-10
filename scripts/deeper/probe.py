"""Each tune: R, RR, rate, sync, the buffered core's tracked effects,
WS_EARLY and WS_SKIP after init, and the plain core's halts over F frames
(F=frames, default R + (R - RR)). Usage probe.py tune... (MAP=1, ABS=1)."""
import sys, re
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/deeper/tools')
from common import *
from unicorn import UC_HOOK_CODE
t.PCREL = os.environ.get('ABS') != '1'
defs = ['-dYMXR_PCREL=0'] if not t.PCREL else []
if os.environ.get('MAP') == '1':
    defs.append(t.MAP_ON)
plain, buffered = t.build(defs), t.build(defs + [t.BUF_ON])
HALT = re.compile(r'ymxr_[a-z]+([0-3])_halt$')
for p in sys.argv[1:]:
    pair = t.buffered_pair(p, WORK, plain, buffered, 4)
    name = os.path.basename(p)[:40]
    if isinstance(pair, str):
        print(name, 'left out', pair); continue
    tune, one, other = pair
    sym = buffered[1]
    ws = t.BUFFERED_WS
    at = lambda n: t.equate(n, sym)
    trk = [other.byte(ws + at('WS_FX') + e * at('FX_SIZE') + at('FX_TRK')) for e in range(4)]
    early = other.byte(ws + at('WS_EARLY')); skip = other.byte(ws + at('WS_SKIP'))
    halts = {plain[0] and t.CODE + a: int(m.group(1)) for n, a in plain[1].items()
             for m in [HALT.match(n)] if m and bytes(one.mu.mem_read(t.CODE + a, 2)) == b"\x02\x38"}
    got = []
    st = {'f': 0}
    def hh(mu, address, size, e):
        got.append((st['f'], e))
    for a, e in halts.items():
        one.mu.hook_add(UC_HOOK_CODE, hh, user_data=e, begin=a, end=a)
    timers = t.Timers.of_machine(one, tune.effects, t.claims_of(one, ws, plain[1], tune.claim_list is not None))
    timers.apply(one.mfp)
    F = int(os.environ.get('F', tune.R + (tune.R - tune.RR)))
    clocks = t.MFP_CLOCK / tune.rate
    n = 0
    for f in range(F):
        st['f'] = f
        r = one.call('play', a0=ws)
        if r == 0xFFFFFFFF:
            break
        timers.apply(one.mfp)
        for i in timers.due(clocks):
            one.interrupt(t.TIMER[i]['vector'])
            timers.apply(one.mfp)
        n += 1
    first = [g for g in got if g[0] < tune.R]
    print('%-40s R %d RR %d rate %d sync %d effects %s trk %s early %d skip %d; %d frames, halts %d (first pass %d)' % (
        name, tune.R, tune.RR, tune.rate, bool(tune.syncs), format(tune.effects, '08b'), trk, early, skip, n, len(got), len(first)))
