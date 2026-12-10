import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import lsim
for T, P in ((10000, 50), (256, 4), (51200, 200), (12800, 64)):
    for d in (0, 400):
        for every in (1, 4):
            print('T', T, 'P', P, 'delta', d, 'every', every)
            for name, LH, L0 in lsim.CASES[:1] + lsim.CASES[4:6]:
                print('   %-24s' % name, lsim.table(LH, L0, T, P, 100, every, delta=d))
