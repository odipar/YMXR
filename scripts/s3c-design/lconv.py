import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import lsim
for J, spike in ((100, 0.15), (506, 0.4)):
    for every in (1, 4):
        for name, LH, L0 in (lsim.CASES[0], lsim.CASES[4], lsim.CASES[5]):
            worst = {}
            for seed in range(20):
                errs = lsim.run(LH, L0, 10000, 50, J, every, frames=1100, spike=spike, seed=seed)
                for k, e, L in errs:
                    if k in (8, 16, 32, 64, 128, 256, 512, 1024):
                        worst[k] = max(worst.get(k, 0), abs(L - LH))
            print("J %d every %d %-24s" % (J, every, name),
                  " ".join("%d:%.1f" % (k, worst[k]) for k in sorted(worst)))
