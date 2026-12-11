# The symbol at or before a core address: sym.py ADDR [defer] [map]
import sys, os
args = sys.argv[1:]
sys.argv = ["x", "-ticked"] + (["-map"] if "map" in args else [])
sys.path.insert(0, os.path.expanduser("~/git/YMXR-473/68k/test/emu"))
import test_ymxr as T
d = (["-dYMXR_MAP=1"] if "map" in args else []) + (["-dYMXR_DEFER=1"] if "defer" in args else [])
code, s = T.build(d + [T.BUF_ON])
at = int(args[0], 16) - T.CODE
best = max(((v, k) for k, v in s.items() if v <= at), default=None)
near = sorted((v, k) for k, v in s.items() if abs(v - at) < 40)
print("offset %x" % at, best, near)
