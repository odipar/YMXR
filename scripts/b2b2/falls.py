# Ad-hoc tune past the page reach whose effect A fills a fallback page
# through each site: a remap from the identity (ymxr_page), a remap
# between transformations (_rmiss), a start of the general kind (.lfall)
# and a start of a kind of three columns (.kfall). Prints its path.
import sys, os, shutil
sys.argv = ['x', '-map']
sys.path.insert(0, '/Users/rapido/git/YMXR-473/68k/test/emu')
import test_ymxr as t
first, second = 96, 20
tables = [("T%d" % n, [(k * (2 * (n % 8) + 1) + n // 8 + 1) % 16 for k in range(16)])
          for n in range(first + second)]
ramp = ("ramp", list(range(16)), 0)
voice = ("voice A", [[0, 1, 15], [128, 1, 12], [0, 2, 9], [128, 2, 6]], 0)
a = {0: ("start", 1, 8, 50, 100, 1, 1, 0, [1])}
a.update({r: ("remap", [1 + r]) for r in range(1, first)})
d = {0: ("start", 1, 9, 50, 100, 1, 1, 0, [first + 1])}
d.update({r: ("remap", [second + 1 + r]) for r in range(first - second + 1, first)})
rows = first
def fresh():
    n = len(tables) + 1
    tables.append(("W%d" % n, [(2 * k + n) % 16 for k in range(16)]))
    return n
plan = []
plan.append(("start", 1, 8, 50, 100, 1, 1, 0, 0))            # the identity
plan.append(("remap", [fresh()]))                           # slow: ymxr_page fills
plan.append(("remap", 0))                                   # to the identity
plan.append(("remap", [fresh()]))                           # slow again, the other page
plan.append(("remap", [fresh()]))                           # fast: _rmiss
plan.append(("start", 1, 8, 50, 100, 1, 0, 0, [fresh()]))   # .lfall, row kept
plan.append(("remap", 0))
c = {}
for op in plan:
    a[rows] = op
    rows += 2
c[rows] = ("start", 2, 18, 50, 100, 1, 1, 0, [0, 0, fresh()])     # .kfall
c[rows + 2] = ("start", 2, 18, 50, 100, 1, 0, 0, [0, 0, fresh()]) # .kfall, row kept
c[rows + 4] = ("remap", [0, 0, fresh()])                          # _rmiss of a kind
c[rows + 6] = ("remap", 0)
c[rows + 8] = ("remap", [0, 0, fresh()])                          # ymxr_page of a kind
rows += 10
tune = t.effects_tune("fallback fills at each site", rows + 8, [ramp, voice],
                      {"A": a, "C": c, "D": d}, transformations=tables)
at, version = t.built("falls", tune)
out = os.path.join(os.environ["OUTDIR"], "falls.ymxr")
shutil.copy(at, out)
print(out, version)
