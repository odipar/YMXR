import sys, os
sys.path.insert(0, os.path.dirname(__file__))
from common import *
path = sys.argv[1]
old_call = t.Machine.call
def call(self, name, *a, **k):
    if name == "play" and "ymxr_bring" not in self.symbols:
        s = self.symbols
        r = t.BUFFERED_WS + t.equate("WS_FX", s)
        print("plain play: pend %02X vec %X armed %X ctrl %02X" % (
            self.byte(r + t.equate("FX_PENDING", s)), self.long(0x134),
            self.long(r + t.equate("FX_ARMED", s)), self.byte(0xFFFFFA19)))
    return old_call(self, name, *a, **k)
t.Machine.call = call
old_int = t.Machine.interrupt
def interrupt(self, vector):
    print("interrupt", hex(vector), hex(self.long(vector)))
    old_int(self, vector)
    print("  mfp", self.mfp)
t.Machine.interrupt = interrupt
try:
    print(t.advance_runs([path]))
except BaseException as x:
    print("exit", repr(x)[:300])
