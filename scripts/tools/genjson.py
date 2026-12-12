"""The YMXS structures of the probes p1 to p14 (z2/mkp.py) and of the rig's
twenty deferred cases (test_ymxr.py, deferred), written through the rig's
effects_tune, into json/: probes.json, deferred-probes.json and
deferred-starts.json, each a multi of its tunes in order."""
import json, os, re, sys
sys.path.insert(0, '.')
import rigtune
t = rigtune.t

fall = ("fall", list(range(15, -1, -1)), None)
slow, mid, quick = (200, 200), (100, 100), (50, 64)
V10 = [k * 10 // 15 for k in range(16)]
maps = [("V10", V10), ("keys", [k % 32 for k in range(256)])]
def start(source, cut=None, target=8, rate=slow, tr=1, pr=1, deferred=0, mapping=0):
    return ("start", source, target, rate[0], rate[1], tr, pr, deferred, mapping, cut)
def recut(first, last):
    return ("recut", first, last)
cases = [
    ("p1 recuts after the halt of a start under a cut", [fall], {
        "A": {0: start(1, (0, 2), rate=quick), 1: recut(0, 15), 2: recut(1, 9),
              4: ("stop",)}}),
    ("p2 a recut after the halt of a start under a cut", [fall], {
        "A": {0: start(1, (0, 2), rate=quick), 1: recut(0, 15), 3: ("stop",)}}),
    ("p3 a recut after the halt of a start of the whole table", [fall], {
        "A": {0: start(1, None, rate=quick), 2: recut(0, 9), 4: ("stop",)}}),
    ("p4 a move to cnt and then recuts across the halt", [fall], {
        "A": {0: start(1, None, rate=quick), 1: recut(2, 14), 2: recut(0, 15),
              3: recut(5, 15), 5: ("stop",)}}),
    ("p5 a resolve after the halt of a start under a cut", [fall], {
        "A": {0: start(1, (0, 3), rate=mid), 1: recut(0, 15), 2: recut(1, 9),
              3: recut(0, 15), 4: recut(1, 9), 5: recut(0, 15), 6: recut(1, 9),
              7: recut(0, 15), 8: recut(1, 9), 10: ("stop",)}}),
    ("p6 a resolve after the halt of a start under cut 0", [fall], {
        "A": {0: start(1, (0, 3), rate=mid), 1: recut(0, 15), 2: recut(0, 15),
              6: ("stop",)},
        "B": {0: start(1, None, target=9, rate=quick), 1: recut(1, 14), 2: recut(0, 15),
              6: ("stop",)}}),
    ("p7 a remap after the halt of a start under a cut", [fall], {
        "A": {0: start(1, (0, 3), rate=mid, mapping=[1]), 1: recut(0, 15),
              2: ("remap", [2]), 6: ("stop",)}}, maps),
]
loop = ("loop", list(range(15, -1, -1)), 4)
cases += [
    ("p8 a remap of a start under cut 0", [fall], {
        "A": {0: start(1, None, rate=slow), 1: ("remap", [1]), 2: recut(2, 14),
              4: ("stop",)}}, maps[:1]),
    ("p9 a place reset of a start under cut 0", [fall], {
        "A": {0: start(1, None, rate=slow), 2: ("retune", 200, 200, 0, 1),
              3: recut(3, 12), 5: ("stop",)}}),
    ("p10 a start under cut 0 at the running row", [fall], {
        "A": {0: start(1, None, rate=slow), 2: start(1, None, rate=slow, pr=0),
              3: recut(1, 9), 5: ("stop",)}}),
    ("p11 a deferred start under cut 0", [fall], {
        "A": {0: start(1, None, rate=quick, deferred=1), 1: recut(2, 14),
              2: start(1, None, rate=quick, deferred=1), 3: recut(0, 15), 5: ("stop",)}}),
    ("p12 recuts of a looping source under cut 0", [loop], {
        "A": {0: start(1, None, rate=mid), 1: recut(2, 14), 2: recut(0, 15),
              4: ("stop",)}}),
    ("p13 a move to cnt while a deferred start is pending", [loop], {
        "A": {0: start(1, None, rate=mid), 1: start(1, None, rate=mid, deferred=1),
              2: recut(2, 14), 3: recut(0, 15), 6: ("stop",)}}),
    ("p14 a deferred start of a source that plays once under cut 0", [fall, loop], {
        "A": {0: start(2, None, rate=mid), 1: start(1, None, rate=quick, deferred=1),
              3: recut(2, 14), 4: recut(0, 15), 7: ("stop",)}}),
]
probes = []
for title, sources, timers, *more in cases:
    through = next((one for one in more if isinstance(one, list)), None)
    probes.append(t.effects_tune(title, 12, sources, timers, cuts=True,
                                 transformations=through))

# the rig's deferred cases (test_ymxr.py, deferred)
loop = ("loop of four", [15, 12, 9, 6], 0)
fall = ("fall", list(range(15, -1, -1)), None)
square = ("square", [15, 0], 0)
other = ("square two", [13, 2], 0)
held = ("one row", [11], 0)
three = ("three rows", [10, 5, 1], 0)
voice = ("voice A", [[0, 1, 15], [128, 1, 12], [0, 2, 9], [128, 2, 6]], 0)
slow, quick = (200, 200), (50, 100)
V10, V5, V0 = ([k * n // 15 for k in range(16)] for n in (10, 5, 0))
two_maps, three_maps = [("V10", V10), ("V5", V5)], [("V10", V10), ("V5", V5), ("V0", V0)]
def start(source, target=8, rate=slow, tr=1, pr=1, deferred=0, mapping=None):
    return ("start", source, target, rate[0], rate[1], tr, pr, deferred) + (
        () if mapping is None else (mapping,))
def remap(mapping):
    return ("remap", mapping)
src = open(rigtune.T + '/rig/68k/test/emu/test_ymxr.py').read()
a = src.index('    cases = [\n        ("a fall after a loop"')
b = src.index('    played = mapped = stops = 0', a)
block = src[a:b]
ns = dict(loop=loop, fall=fall, square=square, other=other, held=held, three=three,
          voice=voice, slow=slow, quick=quick, two_maps=two_maps, three_maps=three_maps,
          start=start, remap=remap)
exec('\n'.join(line[4:] for line in block.splitlines()), ns)
deferred = []
for title, sources, timers, *through in ns['cases']:
    tune = t.effects_tune(title, 24, sources, timers,
                          transformations=through[0] if through else None)
    if len(through) > 1:
        tune["tunes"][0]["rate"] = through[1]
    deferred.append((re.sub(r"[^a-z]+", "-", title), tune))

os.makedirs('json', exist_ok=True)
def out(name, structures):
    with open('json/' + name, 'w') as f:
        for one in structures:
            f.write(json.dumps(one, indent=1) + '\n')
out('probes.json', probes[:10])
out('deferred-probes.json', probes[10:])
out('deferred-starts.json', [tune for _, tune in deferred])
print([name for name, _ in deferred])
