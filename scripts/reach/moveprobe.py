"""fallback_tune on the plain MAP core, the buffered one, and the buffered
one with 1,234 bytes after the handlers (exp2): the reach past the core,
the pages init fills, and init's result, the area after the tune as the
rig places it and right after the core."""
import os, sys, tempfile
sys.path.insert(0, sys.argv[1]); os.chdir(sys.argv[1])
import test_ymxr as t
cores = (("plain", t.build(["-dYMXR_MAP=1"])),
         ("buffered", t.build(["-dYMXR_MAP=1", "-dYMXR_BUFFERED=1"])),
         ("moved", t.assemble("YMXR.S", ("-dYMXR_BUFFERED=1", "-dYMXR_MAP=1"), sources=sys.argv[2])))
bound = t.bind(open(t.fallback_tune(), "rb").read(), tempfile.mkdtemp())
count, entries = t.list_of(bound)
for name, (code, sy) in cores:
    tail = len(code) - sy["ymxr_handlers"]
    for after in (True, False):
        t.AREA_AFTER = after
        m = t.Machine(code, sy, bound)
        plan = t.plan_of(count, entries, m.reach, t.fallback_of(sy)) if m.pages[0] else None
        r = m.call("init", a0=t.FILE, a1=t.WORK + 0x100)
        print("%-8s handlers %5d tail %5d reach past the core %5d  area %s: %s of %d pages, init %s" % (
            name, sy["ymxr_handlers"], tail, 32767 - tail, "after the tune" if after else "after the core",
            plan[0] if plan else None, len(entries), "0" if r == 0 else "-1"))
t.AREA_AFTER = False
