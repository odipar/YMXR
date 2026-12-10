"""The farthest label a word's displacement or index from ymxr_base
reaches, in each listing named."""
import sys, re
names = ("ymxr_pw ymxr_pw0 ymxr_pt ymxr_pt0 ymxr_ps ymxr_ps0 ymxr_pone ymxr_pk ymxr_pk0 "
         "ymxr_pl ymxr_pl0 ymxr_pmv ymxr_psq ymxr_pfill ymxr_pcd ymxr_psync ymxr_pss "
         "ymxr_pfirst ymxr_bended ymxr_bclaim ymxr_bsy1 ymxr_bsy2 ymxr_bsy3 ymxr_bsy4 "
         "ymxr_bsy5 ymxr_bri1 ymxr_bri2 ymxr_bri3 ymxr_bri4 ymxr_bri5 ymxr_bwi1 ymxr_bwi2 "
         "ymxr_bwi3 ymxr_bwi4 ymxr_bfr1 ymxr_bfr2").split()
for f in sys.argv[1:]:
    a = {}
    for line in open(f, errors="replace"):
        p = line.split()
        for i in range(0, len(p) - 2, 3):
            if p[i + 2] == "t" and len(p[i + 1]) == 16:
                try:
                    a.setdefault(p[i], int(p[i + 1], 16))
                except ValueError:
                    pass
    far = max((a[n], n) for n in names if n in a)
    kinds = a.get("ymxr_kinds")
    print("%-50s %-12s %6d  kinds %s  handlers %d  end %d" % (
        f.split("/")[-1][:50], far[1], far[0], kinds, a["ymxr_handlers"], a["ymxr_end"]))
