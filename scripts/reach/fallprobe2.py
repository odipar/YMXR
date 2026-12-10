"""fallback_tune with the area right after the core and the tune right
after the area, on even + 2 rather than a 256-byte boundary + 2; and the
room the rounding leaves, by core."""
import os, sys, tempfile
sys.path.insert(0, sys.argv[1]); os.chdir(sys.argv[1])
import test_ymxr as t
plain = t.build(["-dYMXR_MAP=1"])
buf = t.build(["-dYMXR_MAP=1", "-dYMXR_BUFFERED=1"])
bound = t.bind(open(t.fallback_tune(), "rb").read(), tempfile.mkdtemp())
rounded = t.placed
for mode in ("256", "even"):
    if mode == "even":
        t.placed = lambda length: ((t.CODE + length + 1) & ~1) + 2
    for name, (code, sy) in (("plain", plain), ("buffered", buf)):
        t.AREA_AFTER = False
        m = t.Machine(code, sy, bound)
        h = t.CODE + sy["ymxr_handlers"]
        r = m.call("init", a0=t.FILE, a1=t.WORK + 0x100)
        # the largest shift of the tune further off that init still takes
        print("%-5s %-8s FILE-handlers=%d init=%s" % (mode, name, t.FILE - h, hex(r)))
t.placed = rounded
# the bytes past FILE the sources reach: slide FILE on the plain core
code, sy = plain
h = t.CODE + sy["ymxr_handlers"]
t.placed = lambda length: ((t.CODE + length + 1) & ~1) + 2
for extra in range(0, 400, 2):
    t.placed = lambda length, e=extra: ((t.CODE + length + 1) & ~1) + 2 + e
    m = t.Machine(code, sy, bound)
    if m.call("init", a0=t.FILE, a1=t.WORK + 0x100) != 0:
        print("plain: init reports -1 from FILE-handlers=%d; the sources end %d bytes past FILE" % (
            t.FILE - h, 32767 - (t.FILE - 2 - h) ))
        break
t.placed = rounded
