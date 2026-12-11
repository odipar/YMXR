# At a wait that finds no tick within 2G: the timers, the test's effect
# and the frame's head. Run by trace.sh's environment with this file.
import sys, os, struct
TUNES = os.environ["TUNES"].split()
sys.argv = ["x"] + os.environ.get("FLAGS", "").split() + ["-ticked",
            "-frames%s" % os.environ.get("FRAMES", "20"),
            "-near%s" % os.environ.get("G", "2048")] + TUNES
sys.path.insert(0, os.path.expanduser("~/git/YMXR-473/68k/test/emu"))
import test_ymxr as T
from unicorn.m68k_const import UC_M68K_REG_D4, UC_M68K_REG_D1, UC_M68K_REG_A2
MACH = []
oi = T.NearModel.__init__
def init(self, m, symbols, tune, G, late):
    oi(self, m, symbols, tune, G, late)
    MACH[:] = [m, symbols, self]
    from unicorn.m68k_const import UC_M68K_REG_D3, UC_M68K_REG_D0, UC_M68K_REG_A7
    for l in ("ymxr_mnear", "ymxr_mhset", "ymxr_mhnow", "ymxr_bnset", "ymxr_mone", "ymxr_mscan", "ymxr_mperf", "ymxr_mpf", "ymxr_bnmove"):
        if l not in symbols: continue
        def h(mu, address, size, data, l=l):
            ret = struct.unpack(">I", mu.mem_read(mu.reg_read(UC_M68K_REG_A7), 4))[0]
            print("  %s d0 %d d1 %x d3 %d from %x" % (l, struct.unpack(">i", struct.pack(">I", mu.reg_read(UC_M68K_REG_D0) & 0xFFFFFFFF))[0],
                  mu.reg_read(UC_M68K_REG_D1) & 0xFFFFFFFF, mu.reg_read(UC_M68K_REG_D3) & 0xFFFFFFFF, ret - T.CODE))
        m.mu.hook_add(T.UC_HOOK_CODE, h, begin=T.CODE + symbols[l], end=T.CODE + symbols[l])
T.NearModel.__init__ = init
os_ = T.Timers.soonest
def soonest(self, limit):
    i = os_(self, limit)
    if i is None and MACH:
        m, s, model = MACH
        mu = m.mu
        pc = mu.reg_read(T.UC_M68K_REG_PC)
        print("bound: pc %x (pnhw %x pnsw %x) d4 %x d1 %x a2 %x" % (
            pc - T.CODE, s["ymxr_pnhw"], s.get("ymxr_pnsw", 0), mu.reg_read(UC_M68K_REG_D4),
            mu.reg_read(UC_M68K_REG_D1), mu.reg_read(UC_M68K_REG_A2)))
        for e in range(4):
            print("  e%d mode %s phase %s period %s live %s ctrl %02x vec %08x" % (
                e, self.mode[e], self.phase[e], self.period(e), self.live(e),
                m.byte(T.TIMER[e]["ctrl"]), m.long(T.TIMER[e]["vector"])))
        print("  limit", limit, "now", self.now)
    return i
T.Timers.soonest = soonest
try:
    T.main()
except SystemExit as x:
    print("exit", x)
