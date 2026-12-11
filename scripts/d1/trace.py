# Counts the calls of core routines in a -near run, and the rig's near
# rule at each halt it follows. Run by trace.sh.
import sys, os
TUNES = os.environ["TUNES"].split()
sys.argv = ["x"] + os.environ.get("FLAGS", "-map").split() + ["-ticked",
            "-frames%s" % os.environ.get("FRAMES", "200"),
            "-near%s" % os.environ.get("G", "2048")] + TUNES
sys.path.insert(0, os.path.expanduser("~/git/YMXR-473/68k/test/emu"))
import test_ymxr as T
from collections import Counter
hits, seen = Counter(), Counter()
LABELS = os.environ.get("LABELS", "ymxr_mhset ymxr_mhnow ymxr_bnset ymxr_bnmove "
                        "ymxr_pnhalt ymxr_pnhw ymxr_pnswitch ymxr_pnsw ymxr_pnact "
                        "ymxr_mone ymxr_bres ymxr_mnear ymxr_mscan ymxr_ptailn").split()
oh = T.NearModel.halt_frame
def hf(self, last, base, e=None):
    h = oh(self, last, base, e)
    seen[(round((last - base * self.L) / 65536), self.rule(last, base)[1])] += 1
    return h
T.NearModel.halt_frame = hf
oi = T.NearModel.__init__
def init(self, m, symbols, tune, G, late):
    oi(self, m, symbols, tune, G, late)
    for l in LABELS:
        if l not in symbols:
            continue
        def h(mu, address, size, data, l=l):
            d0 = mu.reg_read(T.UC_M68K_REG_D0) & 0xFFFFFFFF
            hits[(l, d0 if l in ("ymxr_mhset", "ymxr_mhnow") else 0)] += 1
        at = T.CODE + symbols[l]
        m.mu.hook_add(T.UC_HOOK_CODE, h, begin=at, end=at)
T.NearModel.__init__ = init
try:
    T.main()
except SystemExit as x:
    print("exit", x)
print("calls", sorted(hits.items()))
print("halts (D, near)", sorted(seen.items())[:30])
