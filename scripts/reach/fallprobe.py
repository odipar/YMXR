"""Layout of fallback_tune on the plain and the buffered MAP core, PCREL,
with the area after the core (AREA_AFTER False) and after the tune."""
import os, sys, tempfile
sys.path.insert(0, sys.argv[1])
os.chdir(sys.argv[1])
import test_ymxr as t
plain = t.build(["-dYMXR_MAP=1"])
buf = t.build(["-dYMXR_MAP=1", "-dYMXR_BUFFERED=1"])
at = t.fallback_tune()
work = tempfile.mkdtemp()
bound = t.bind(open(at, "rb").read(), work)
print("bound tune bytes", len(bound))
for name, (code, sy) in (("plain", plain), ("buffered", buf)):
    for after in (False, True):
        t.AREA_AFTER = after
        m = t.Machine(code, sy, bound)
        h = t.CODE + sy["ymxr_handlers"]
        r = m.call("init", a0=t.FILE, a1=t.WORK + 0x100) if "-ws" not in sys.argv else None
        print("%-8s after=%d len=%d handlers=%d tail=%d area=%#x pages=%d FILE=%#x tune_end-handlers=%d init=%s" % (
            name, after, len(code), sy["ymxr_handlers"], len(code) - sy["ymxr_handlers"],
            m.pages[0], m.pages[1] - m.pages[0], t.FILE, t.FILE + len(bound) - h, hex(r) if r is not None else r))
t.AREA_AFTER = False
