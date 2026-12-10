"""buffered_builds of the rig under -map on each switch set a buffered run
takes, on the tree; then on exp4, whose copy.S has 2 bytes more in the
buffered core, under -abs."""
import os, sys
sys.path.insert(0, sys.argv[1]); os.chdir(sys.argv[1])
import test_ymxr as t
t.MAP = True
for perf in (0, 1):
    for abs_ in (0, 1):
        for cb in (0, 1):
            d = (["-dYMXR_PERF=1"] if perf else []) + (["-dYMXR_PCREL=0"] if abs_ else []) \
                + [t.MAP_ON] + ([t.CB_ON] if cb else [])
            t.DEFINES[:] = d
            plain, buf = t.buffered_builds()
            print("%-55s plain %5d buffered %5d: passes" % (" ".join(d), len(plain[0]) - plain[1]["ymxr_handlers"],
                  len(buf[0]) - buf[1]["ymxr_handlers"]))
t.ROOT = sys.argv[2]
t._BUILT.clear()
t.DEFINES[:] = ["-dYMXR_PCREL=0", t.MAP_ON]
try:
    t.buffered_builds()
    print("exp4 -abs: passes")
except AssertionError as e:
    print("exp4 -abs: AssertionError:", e)
