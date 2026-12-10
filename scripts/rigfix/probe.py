"""Writes probe_hat.py beside the rig of tree argv[1]: the rig with
STUB_FRAMES from argv[2] and a line at the end of the Hatari pass's count,
each effect's ticks on Hatari against the ticks the rates allow, and the
mean frame in MFP clocks."""
import os
import sys

emu = os.path.join(sys.argv[1], "68k", "test", "emu")
s = open(os.path.join(emu, "test_ymxr.py")).read()
old = "STUB_FRAMES = 2000\n"
assert s.count(old) == 1
s = s.replace(old, "STUB_FRAMES = %d\n" % int(sys.argv[2]))
old = "    for i in range(4):\n        if expected[i] or counted[i]:\n            allowed"
assert s.count(old) == 1
probe = ("    print('PROBE MFP_PER_CPU %.6f, frames %d, mean frame %.1f MFP clocks; "
         "effect: Hatari / the rates' % (MFP_PER_CPU, played, sum(c for _, c, _, _ in "
         "frames[first:first + played]) / played) + ''.join(', %d: %d / %d' % (i, counted[i], "
         "expected[i]) for i in range(4) if counted[i] or expected[i]))\n")
s = s.replace(old, probe + old)
open(os.path.join(emu, "probe_hat.py"), "w").write(s)
