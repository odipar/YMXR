import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import lsim
for every in (1, 4, 8):
    print("every", every)
    for name, LH, L0 in lsim.CASES:
        print("  %-26s %s" % (name, lsim.table(LH, L0, 10000, 50, 100, every)))
