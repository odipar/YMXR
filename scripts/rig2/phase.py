"""-ticked -hostc... with the accumulator at ACC in place of 0 at the
start: a host whose Timer C pattern starts at another phase. Usage:
ACC=n phase.py flags... tune."""
import sys, os
E = '/private/tmp/claude-504/s/030295990810/scratchpad/rig2/tree/68k/test/emu'
sys.path.insert(0, E)
os.chdir(E)
import test_ymxr as t
init = t.HostC.__init__
def phased(self, rate, clock=None):
    init(self, rate, clock)
    self.acc = int(os.environ["ACC"])
t.HostC.__init__ = phased
t.main()
