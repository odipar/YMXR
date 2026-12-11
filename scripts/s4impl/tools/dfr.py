"""dfr.py tune [frames] [effects]: -ticked on the buffered defer core (MAP=1
for -map, ABS=1 for -abs) with each head's deferred-start fields printed."""
import sys, os
sys.path.insert(0, os.path.dirname(__file__))
from common import *
t.PCREL = os.environ.get('ABS') != '1'
if not t.PCREL:
    t.DEFINES.append('-dYMXR_PCREL=0')
if os.environ.get('MAP') == '1':
    t.MAP = True
    t.DEFINES.append(t.MAP_ON)
path = sys.argv[1]
frames = int(sys.argv[2]) if len(sys.argv) > 2 else 40
effects = [int(c) for c in sys.argv[3]] if len(sys.argv) > 3 else [0, 1, 2, 3]
t.buffered_frames = lambda: frames
F = ("FX_PENDING", "FX_PF", "FX_AOK", "FX_AS", "FX_AO", "FX_AR", "FX_BBANK", "FX_SHAPE",
     "FX_SELECT", "FX_COUNT", "FX_MARK", "FX_FHALT", "FX_APLACE", "FX_ABANK", "FX_PD")
L4 = ("FX_PF", "FX_AS", "FX_AO", "FX_AR", "FX_FHALT", "FX_APLACE", "FX_PD")
W2 = ("FX_BBANK", "FX_ABANK")
old_head = t.TickModel._head
def head(self, mu, address, size, data):
    old_head(self, mu, address, size, data)
    m = self.m
    syms = m.symbols
    out = []
    for e in effects:
        r = t.BUFFERED_WS + t.equate("WS_FX", syms) + e * t.equate("FX_SIZE", syms)
        v = {}
        for f in F:
            if f not in syms:
                continue
            at = r + t.equate(f, syms)
            v[f] = m.long(at) if f in L4 else m.word(at) if f in W2 else m.byte(at)
        out.append("e%d pend %02X pf %d aok %d as %d ao %d ar %d bb %X sh %02X sel %d cnt %d mk %02X fh %d ap %d ab %X pd %d" % (
            e, v.get("FX_PENDING", 0), v.get("FX_PF", 0), v.get("FX_AOK", 0), v.get("FX_AS", 0),
            (v.get("FX_AO", 0) ^ 0x80000000) - 0x80000000, v.get("FX_AR", 0), v.get("FX_BBANK", 0),
            v["FX_SHAPE"], v["FX_SELECT"], v["FX_COUNT"], v["FX_MARK"], v["FX_FHALT"],
            v.get("FX_APLACE", 0), v.get("FX_ABANK", 0), v.get("FX_PD", 0)))
    print("head %3d: %s" % (len(self.heads) - 1, " | ".join(out)))
t.TickModel._head = head
old_perf = t.TickModel._perform
def perform(self, mu, address, size, e):
    old_perf(self, mu, address, size, e)
    if self.timers is not None:
        print("  switch e%d at %.1f in the frame" % (e, self.timers.now))
t.TickModel._perform = perform
old_rows = t.TickModel.rows
def rows(self, f, said):
    tune = self.tune
    if f < tune.R:
        row = tune.rows[f]
        print("row %3d: %s" % (f, " ".join("e%d %02X %02X %02X" % (e, row[t.EFFECT + 4 * e + 1], row[t.EFFECT + 4 * e + 2], row[t.EFFECT + 4 * e + 3]) for e in effects)))
    return old_rows(self, f, said)
t.TickModel.rows = rows
try:
    print(t.ticked_runs([path]))
except SystemExit as x:
    print("exit", x)
