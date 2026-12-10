import sys
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s2b-design')
import paths as P
tot = {}
for title, at, kinds in P.t.mapped_tunes():
    n, area, falls, agg = P.run(at, 60)
    for k, v in agg.items():
        tot[k] = tot.get(k, 0) + v
    keys = sorted(k for k in agg if k in ('ymxr_runrow','ymxr_move','ymxr_lfill','ymxr_rlevel','tick_rpage','tick_rid','tick_rslow','ymxr_lkwindow','ymxr_lwindow','ymxr_widereset','tick_place'))
    print('%-60s %s %s' % (title[:60], sorted(kinds), keys))
print(sorted(tot.items()))
