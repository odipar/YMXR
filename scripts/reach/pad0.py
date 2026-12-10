"""The first lookup instance's pad, ymxr_lt0 less ymxr_look, and the tail,
in each listing named."""
import sys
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
    print("%s pad0 %3d  tail %5d  window %5d" % (f.split("/")[-1], a["ymxr_lt0"] - a["ymxr_look"],
          a["ymxr_end"] - a["ymxr_handlers"], a["ymxr_handlers"] - a["ymxr_ref"]))
