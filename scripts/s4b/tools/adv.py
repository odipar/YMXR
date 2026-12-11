"""adv.py tune: -advance on the buffered defer core with the interrupts and
the model's heads of effect 0 printed."""
import sys, os
sys.path.insert(0, os.path.dirname(__file__))
from common import *
t.PCREL = os.environ.get('ABS') != '1'
if not t.PCREL:
    t.DEFINES.append('-dYMXR_PCREL=0')
path = sys.argv[1]
old_int = t.Machine.interrupt
def interrupt(self, vector):
    print("interrupt", hex(vector), hex(self.long(vector)))
    old_int(self, vector)
t.Machine.interrupt = interrupt
old_head = t.TickModel._head
def head(self, mu, address, size, data):
    old_head(self, mu, address, size, data)
    h = self.heads[-1][0]
    print("head %d e0" % (len(self.heads) - 1), {k: h[k] for k in ("FX_PENDING", "FX_PF", "FX_SELECT")})
t.TickModel._head = head
try:
    print(t.advance_runs([path]))
except BaseException as x:
    print("exit", repr(x)[:300])
