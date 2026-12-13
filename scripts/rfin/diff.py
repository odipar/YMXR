"""diff.py listing: the label differences the 68k writes as word
immediates (init.S, lookup_prefill.S, sync.S), each past 32,767 bytes, a
line each: adda.w sign-extends its immediate, and add.w adds it modulo
2^16."""
import sys
lst = open(sys.argv[1]).read().splitlines()
sym = {}
for line in lst:
    p = line.split()
    for i in range(0, len(p) - 2, 3):
        if p[i + 2] in ('t', 'a') and len(p[i + 1]) == 16:
            try:
                sym.setdefault(p[i], int(p[i + 1], 16))
            except ValueError:
                pass
for to, frm, how in (("ymxr_cwide0", "ymxr_tick0", "adda.w"), ("ymxr_lhalt0", "ymxr_tick0", "adda.w"),
                     ("ymxr_reach", "ymxr_tick0", "adda.w"), ("ymxr_end", "ymxr_tick0", "adda.w"),
                     ("ymxr_pws", "ymxr_pw", "add.w"), ("ymxr_fv", "ymxr_bbase", "add.w")):
    if to in sym and frm in sym and abs(sym[to] - sym[frm]) > 32767:
        print("%s #%s-%s: %d" % (how, to, frm, sym[to] - sym[frm]))
