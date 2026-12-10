"""-ticked -hostc200 with Timer C at 96 Hz ($7, 128) in place of 200 Hz: a
coarse host whose play calls are 1 or 2 periods of 25,600 cycles apart, to
see the rig's report of wrong answers. Usage: coarse.py flags... tune."""
import sys, os
E = '/private/tmp/claude-504/s/030295990810/scratchpad/rig2/tree/68k/test/emu'
sys.path.insert(0, E)
os.chdir(E)
import test_ymxr as t
init = t.HostC.__init__
def coarse(self, rate, clock=None):
    init(self, rate, tuple(map(int, os.environ.get("CLOCK", "7,128,96").split(","))) if clock else None)
t.HostC.__init__ = coarse
t.main()
