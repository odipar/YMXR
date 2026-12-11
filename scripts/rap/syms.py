import sys
sym={}
for line in open(sys.argv[1]):
    p=line.split()
    for i in range(0,len(p)-2,3):
        if p[i+2] in('t','a') and len(p[i+1])==16:
            try: sym.setdefault(p[i],int(p[i+1],16))
            except: pass
for a,b in [('ymxr_btest','ymxr_timers'),('ymxr_bvec','ymxr_timers'),('ymxr_bbase','ymxr_pnct'),('ymxr_bbase','ymxr_pxkt'),('ymxr_bbase','ymxr_pnc'),('ymxr_bbase','ymxr_bres')]:
    print(a,hex(sym[a]),b,hex(sym[b]),sym[b]-sym[a])
for k in ('FX_SIZE','WS_BASE','FRAME_MAX','FX_RECUT','MARK_RECUTS'):
    print(k,sym.get(k))
