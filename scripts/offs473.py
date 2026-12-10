import os, sys, tempfile, shutil, atexit
tempfile.tempdir = tempfile.mkdtemp(dir="/private/tmp/claude-504/s/030295990810/scratchpad")
atexit.register(shutil.rmtree, tempfile.tempdir, True)
tree = os.path.expanduser(sys.argv[1]); flags = sys.argv[2:]
os.environ.setdefault("DTX_WRITE", os.path.expanduser("~/git/DTX/bin/dtx-write"))
sys.argv = ["x"]
sys.path.insert(0, os.path.join(tree, "68k", "test", "emu"))
import test_ymxr as t
code, sy = t.build([getattr(t, f, f) for f in flags])[:2]
for p, n in (("TICK", "ymxr_tick0"), ("TICKC", "ymxr_cnt0"), ("TW2", "ymxr_two0"), ("TW3", "ymxr_three0"), ("TWC", "ymxr_env0"), ("TWCT", "ymxr_cwide0")):
    b = sy[n]; g = lambda s, k: sy[n + s] - b + k if n + s in sy else None
    print(p, "sel1", g("_sel1", 3) or g("_row", 3), "ptr1", g("_ptr1", 2) or g("_row", 8), "sel2", g("_sel2", 3), "ptr2", g("_ptr2", 2),
          "sel3", g("_sel3", 3), "ptr3", g("_ptr3", 2), "cells", g("_loop1", 2) or g("_mark", 2), "last", g("_last", 0) or g("_mark", 0),
          "cnt", g("_cnt", 2), "size", None)
