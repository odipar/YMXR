import sys, os
argv = sys.argv[1:]
flags = [a for a in argv if a.startswith('-')]
sys.argv = ['test_ymxr.py'] + flags
sys.path.insert(0, '/Users/rapido/git/YMXR-473/68k/test/emu')
import test_ymxr as t
t.PCREL = '-abs' not in flags
t.DEFINES[:] = ([t.MAP_ON] if '-map' in flags else []) + (['-dYMXR_PCREL=0'] if not t.PCREL else [])
sys.path.insert(0, os.path.join(t.DTX_REPO, "68k", "test", "emu"))
import test_dtx
t.with_movep(test_dtx)
plain, buffered = t.buffered_builds()
names = t.buffered_names([a for a in argv if not a.startswith('-')][:1], None)
work = '/private/tmp/claude-504/s/030295990810/scratchpad/b2b1/tmp/w'
os.makedirs(work, exist_ok=True)
n = int(next((a[7:] for a in flags if a.startswith('-frames')), '40'))
_, one, other = t.buffered_pair(names[0], work, plain, buffered, 1)
watch = t.Advances(other, buffered[1])
c = (t.CyclesOn(test_dtx), t.CyclesOn(test_dtx))
c[0].attach(one); c[1].attach(other)
def spent(cc, m, call):
    cc._settle(None); b = cc.cycles; d0 = m.call(call, a0=t.BUFFERED_WS); cc._settle(None); return d0, cc.cycles - b
from unicorn import UC_HOOK_CODE
names_at = {t.CODE + buffered[1][k]: k for k in ("ymxr_elk","ymxr_elkind","ymxr_elsquare","ymxr_elone","ymxr_etick","ymxr_eat","ymxr_esquare","ymxr_eone","ymxr_pl0","ymxr_pt0","ymxr_pt","ymxr_ps0","ymxr_pw0","ymxr_pone","ymxr_lstart","ymxr_brun","ymxr_kindof","ymxr_widereset","ymxr_widestart","ymxr_pcd","ymxr_bclaim","ymxr_lfill","ymxr_remap") if k in buffered[1]}
seen = []
def hk(mu, address, size, data):
    seen.append(names_at[address])
for at in names_at:
    other.mu.hook_add(UC_HOOK_CODE, hk, begin=at, end=at)
for f in range(n):
    seen.clear()
    watch.largest = 0
    _, a = spent(c[1], other, "advance")
    if watch.later: print("later", watch.later); break
    d0, p = spent(c[0], one, "play")
    _, b = spent(c[1], other, "play")
    print("frame %3d plain %6d adv %6d play %6d over %6d slot %4d psg %d" % (f, p, a, b, a + b - p, watch.largest, len(one.psg)))
    print("   ", seen)
    if d0 == 0xFFFFFFFF: break
