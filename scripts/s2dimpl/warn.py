"""warn.py tune frames: ticked_runs of the buffered map core on a tune, and
for each read of a select of another state than the timer's (decision
17), the routine of the read."""
import sys, os, bisect
sys.path.insert(0, os.path.dirname(__file__))
os.environ['MAP'] = '1'
from common import *
from unicorn import *
from unicorn.m68k_const import *
t.DEFINES[:] = [t.MAP_ON]
t.MOST_FRAMES = int(sys.argv[2])
sym = t.build([t.MAP_ON, t.BUF_ON])[1]
rev = sorted((v, k) for k, v in sym.items() if k in sym.text and not k.startswith('.'))
keys = [v for v, _ in rev]
def name(pc):
    i = bisect.bisect_right(keys, pc - t.CODE) - 1
    return "%s+%d" % (rev[i][1], pc - t.CODE - rev[i][0])
orig_init = t.TickModel.__init__
def init(self, m, symbols, tune):
    orig_init(self, m, symbols, tune)
    self.pcs = []
    sel = [t.BUFFERED_WS + self.at["WS_FX"] + e * self.at["FX_SIZE"] + self.at["FX_SELECT"]
           for e in range(4)]
    def acc(mu, kind, address, size, value, e):
        if self.inside:
            while len(self.pcs) < len(self.first):
                self.pcs.append([None] * 4)
            if self.pcs[len(self.first) - 1][e] is None:
                self.pcs[len(self.first) - 1][e] = mu.reg_read(UC_M68K_REG_PC)
    for e, at in enumerate(sel):
        m.mu.hook_add(UC_HOOK_MEM_READ | UC_HOOK_MEM_WRITE, acc, user_data=e, begin=at, end=at)
t.TickModel.__init__ = init
orig_before = t.TickModel.before
def before(self, f, timers):
    n = len(self.wrong)
    r = orig_before(self, f, timers)
    for ff, e in self.wrong[n:]:
        pc = self.pcs[ff][e] if ff < len(self.pcs) else None
        print("wrong frame %d effect %d read %r timer %r at %s loose %r" % (
            ff, e, self.first[ff][e], timers.mode[e], pc and name(pc), self.loose[e]))
    return r
t.TickModel.before = before
print(t.ticked_runs([sys.argv[1]]))
