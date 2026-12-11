"""Two fixtures of a recut of a source that plays once while following
follows it, built as the rig's cut_cases builds its tunes."""
import sys, os, shutil
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import *
fall = ("fall", list(range(15, -1, -1)), None)
slow = (200, 200)
def start(source, cut=None, target=8, rate=slow, tr=1, pr=1, deferred=0, mapping=0):
    return ("start", source, target, rate[0], rate[1], tr, pr, deferred, mapping, cut)
cases = [
    ("x1 a recut that lengthens a followed source then a recut past the old halt", [fall],
     {"A": {0: start(1, (2, 5)), 2: ("recut", 0, 12), 6: ("recut", 0, 9)}}),
    ("x2 a recut that shortens a followed source then a recut and a select after its halt",
     [fall], {"A": {0: start(1, (2, 12)), 2: ("recut", 0, 4), 5: ("recut", 0, 9),
                    7: ("retune", 200, 200, 1, 0)}}),
]
for title, sources, timers in cases:
    tune = t.effects_tune(title, 12, sources, timers, cuts=True)
    at, version = t.built(title.split()[0], tune, checked=False)
    shutil.copy(at, os.path.join(D, 'tunes2', title.split()[0] + '.ymxr'))
    print(title, version)
