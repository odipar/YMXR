"""The rig's S of each tune (test_ymxr.py, slot_bytes) on the cores of
the six families, at G 0, 102 and 506: a line a tune and family."""
import os, sys, glob
sys.path.insert(0, '/Users/rapido/git/YMXR-473-work/tools/proto')
import rigtune
t = rigtune.t
T = rigtune.T
B = "-dYMXR_BUFFERED=1"
fam = {"plain": [B], "defer": [B, t.DEFER_ON], "map": [B, t.MAP_ON],
       "abs-map": [B, t.MAP_ON, "-dYMXR_PCREL=0"], "defer-map": [B, t.DEFER_ON, t.MAP_ON],
       "abs-defer-map": [B, t.DEFER_ON, t.MAP_ON, "-dYMXR_PCREL=0"]}
cores = {k: t.assemble("YMXR_sndh.S", defines=v) for k, v in fam.items()}
paths = sys.argv[1:] or sorted(glob.glob(T + '/tree/doc/conformance/tunes/*.ymxr'))
for p in paths:
    if p.endswith('wrong-version.ymxr'):
        continue
    tune = rigtune.tune_of(p)
    row = []
    for k in fam:
        row.append('%s=%s' % (k, '/'.join(str(t.slot_bytes(tune, cores[k], g)) for g in (0, 102, 506))))
    print('%s effects %02X syncs %d claims %d %s' % (os.path.basename(p), tune.effects, tune.syncs,
          tune.claim_list is not None, ' '.join(row)))
