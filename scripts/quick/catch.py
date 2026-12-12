import runpy, sys, traceback
script = sys.argv[1]; sys.argv = sys.argv[1:]
try:
    runpy.run_path(script, run_name="__main__")
except AssertionError:
    tb = sys.exc_info()[2]
    while tb.tb_next: tb = tb.tb_next
    f = tb.tb_frame.f_locals
    one, other = f["one"], f["other"]
    print("first", f.get("first"), "then", f.get("then"))
    print("psg equal", one.psg == other.psg, len(one.psg), len(other.psg))
    a, b = one.mfp, other.mfp
    print("mfp", len(a), len(b))
    for i in range(max(len(a), len(b))):
        x = a[i] if i < len(a) else None; y = b[i] if i < len(b) else None
        if x != y: print(i, x and (hex(x[0]), x[1]), "vs", y and (hex(y[0]), y[1]))
    if one.psg != other.psg:
        for i in range(max(len(one.psg), len(other.psg))):
            x = one.psg[i] if i < len(one.psg) else None; y = other.psg[i] if i < len(other.psg) else None
            if x != y: print("psg", i, x, "vs", y)
