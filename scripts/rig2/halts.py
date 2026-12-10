"""Each followed start's halt against the play calls, model and host, under
-hostc: usage halts.py flags... tune (with -ticked -hostc...)."""
import sys, os
E = '/private/tmp/claude-504/s/030295990810/scratchpad/rig2/tree/68k/test/emu'
sys.path.insert(0, E)
os.chdir(E)
import test_ymxr as t
if os.environ.get("COARSE"):
    init = t.HostC.__init__
    t.HostC.__init__ = lambda self, rate, clock=None: init(self, rate, (7, 128, 96) if clock else None)
follow = t.TickModel.follow
def traced(self, period=None):
    before = [None if x is None else x[3] for x in self.follows]
    r = follow(self, period)
    for e in range(4):
        x = self.follows[e]
        if x is not None and x[3] != before[e] and self.calls is not None and self.last[e] is not None:
            R, T, first, last = x
            s = self.last[e]
            L = self.L
            f = -(-last // L)          # the first play call at or past the model's halt
            shift = self.shift[e]
            real = last + shift
            print("start f%d e%d R%d T%d: model halt %.1f, %.1f before play f%d; real halt %.1f before play %.1f (shift %.1f, call off %.1f)" % (
                s, e, R, T // 65536, last / 65536.0, (f * L - last) / 65536.0, f,
                (self.play_at(f) - real) / 65536.0, self.play_at(f) / 65536.0, shift / 65536.0,
                (self.play_at(f) - f * L) / 65536.0))
    return r
t.TickModel.follow = traced
t.main()
