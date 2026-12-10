"""The review's tunes under tunes/, each a source that plays once started
with placeReset clear, so init tracks its effect, and rows of other
effects or of the lookup before or at the next row on that effect.
L1: Timers D and C, which share a control register: D's fall halts, then
C's selects, a reset and a stop on the shared register, before D's next
row, a select alone on the halted timer.
L2: Timer A through a transformation: after each halt the next row on A
is a remap alone, a reset with a remap (_rmk, edited in), a remap to the
identity; Timer B through the lookup beside it.
L3: L1 through the lookup on D, D's next row a remap alone in the row of
C's select."""
import os, sys, shutil
D = '/private/tmp/claude-504/s/030295990810/scratchpad/review3'
sys.argv = ['test_ymxr.py']
sys.path.insert(0, D + '/tree/68k/test/emu')
import test_ymxr as t

loop = ("loop of four", [15, 12, 9, 6], 0)
fall = ("fall", list(range(15, -1, -1)), None)
V15 = [k for k in range(16)]
V10 = [k * 10 // 15 for k in range(16)]


def start(source, target, by, count, tr, pr, mapping=None):
    op = ("start", source, target, by, count, tr, pr, 0)
    return op if mapping is None else op + (mapping,)


def save(name, tune, edits=None):
    at, version = t.built(name, tune)
    out = os.path.join(D, 'tunes', name + '.ymxr')
    data = open(at, 'rb').read()
    if edits:
        data = t.edited(data, edits)
    open(out, 'wb').write(data)
    shutil.rmtree(os.path.dirname(at))
    print(out, version)


d1 = {0: start(2, 8, 50, 100, 1, 0), 10: ("retune", 64, 100, 0, 0),
      14: start(2, 8, 50, 100, 0, 0), 22: ("retune", 50, 100, 1, 0), 26: ("stop",)}
c1 = {0: start(1, 9, 50, 120, 1, 1), 4: ("retune", 64, 120, 0, 0),
      6: ("retune", 50, 120, 1, 0), 8: ("stop",), 9: start(1, 9, 50, 120, 1, 1),
      16: ("retune", 64, 120, 0, 0), 18: ("stop",), 19: start(1, 9, 50, 90, 1, 1)}
save('lazy-l1-c-and-d', t.effects_tune("a halt on D, C's selects before D's next row",
                                       32, [loop, fall], {"D": d1, "C": c1}))

a2 = {0: start(2, 8, 50, 100, 1, 0, [1]), 6: ("remap", [2]),
      8: start(2, 8, 50, 100, 1, 0, [1]), 14: ("retune", 50, 100, 1, 0),
      20: start(1, 8, 50, 100, 1, 1, [1]), 24: ("remap", [2]),
      28: start(2, 8, 50, 100, 0, 0), 34: ("remap", 0), 36: ("retune", 64, 100, 0, 0)}
b2 = {0: start(1, 9, 64, 150, 1, 1, [1]), 10: ("remap", [2]), 30: ("remap", [1])}
# row 14: the reset of the halted timer with a remap in its row (_rmk)
save('lazy-l2-lookup-after-the-halt', t.effects_tune(
    "remaps after a halt on A", 40, [loop, fall], {"A": a2, "B": b2},
    transformations=[("V15", V15), ("V10", V10)]), {(14, 30): 0x82})

d3 = {0: start(2, 8, 50, 100, 1, 0, [1]), 10: ("remap", [2]), 12: ("retune", 64, 100, 0, 0),
      14: start(2, 8, 50, 100, 0, 0), 22: ("remap", 0), 24: ("retune", 50, 100, 1, 0),
      26: ("stop",)}
c3 = dict(c1)
c3[10] = ("retune", 64, 120, 0, 0)
c3[22] = ("retune", 50, 90, 0, 0)
save('lazy-l3-c-and-d-through-the-lookup', t.effects_tune(
    "a halt on D through the lookup, a remap in C's row", 32, [loop, fall],
    {"D": d3, "C": c3}, transformations=[("V15", V15), ("V10", V10)]))
