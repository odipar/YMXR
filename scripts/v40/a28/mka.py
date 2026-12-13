"""Probe tunes of the reads of a select by the frame code in a record whose
start the model does not follow (rigtools-notes.md, section 7), not part
of the rig: mka.py [names], into v40/tunes/a28. Each starts a source that
plays once without the place's reset, a control byte below $E0, so its
halt leaves the record's select as the start wrote it; a later row reads
that select, and where it decides a write, a row after it plays the
handler the plain player keeps.

s1  a remap between two transformations (effect.S, _remap, the page)
s2  a remap from the identity (_remap, ymxr_remap and ymxr_rmove)
s3  a remap in a row that resets the timer (_rmk, the select before it)
s4  a recut in a row that resets the timer (_rmk, _xunset)
s5  a recut of cnt after the whole table (ymxr_pnc's testing entry), then
    the place's reset
s6  a recut of cnt (ymxr_pnc's testing entry), then the place's reset
s7  a recut of the general class through a mapping (ymxr_plk)
s8  a deferred start on the halted timer (deferred.S, ymxr_arm)
s9  a start of copy from frame that keeps the select (play.S, ymxr_cread)
s10 a sync of the voice whose period the halted source wrote (SBUSY)
s11 a select on the halted timer of a target of a sync (ymxr_ssel)
s12 s2's remap after a source that loops, whose place the model does not
    follow (the start without the place's reset after it)
s13 s5's recut and place's reset on a source of two columns, its start with
    both resets, $E0
s14 s13 with the start without the place's reset (.fwide, ymxr_pwk)
s15 a recut after the halt of a source the general class recut and a remap
    moved to the identity, at T 10,000: an aim at .fmove (ymxr_pn), which
    runs cnt (ymxr_pnc's testing entry)
k1  a first start that keeps the count, the host's (version 13)
k2  a count alone, then a first start that keeps it, a remap after the halt
k3  a first start under the cut (5, 9) at place 0, a remap after the halt
k4  a start under (5, 9) after a halt at row 2 of (0, 2), a remap after
k5  a start under (1, 9) after a halt at row 2 of (0, 2), a remap after
k6  a select before the first start, which starts the timer
k7  a stop before the first start
k8  s14's rows on a counted source of one column
k9  k6 with the select at T 51,000, past a frame
n8, n10, n11 s8, s10 and s11 without a cut, for the cores without the
    lookup"""
import json
import os
import shutil
import sys
import tempfile
W = '/Users/rapido/git/YMXR-473-work'
T = W + '/v40/rigtools'
os.environ['TMPDIR'] = W + '/v40/tmp'
os.environ['YMXR_JVM_FLAGS'] = '-Djava.io.tmpdir=' + W + '/v40/tmp'
tempfile.tempdir = W + '/v40/tmp'
os.environ['DTX_REPO'] = os.path.expanduser('~/git/DTX')
os.environ['DTX_WRITE'] = os.path.expanduser('~/git/DTX/bin/dtx-write')
wanted = sys.argv[1:]
sys.argv = ['x', '-map']
sys.path.insert(0, T + '/68k/test/emu')
os.chdir(T + '/68k/test/emu')
import test_ymxr as t

fall = ("fall", list(range(15, -1, -1)), None)
high = ("high", [128 + 7 * k for k in range(16)], None)
loop = ("loop of eight", [15, 14, 13, 12, 11, 10, 9, 8], 2)
tones = ("tones", [[40 + 10 * k, 1] for k in range(16)], None)
quick = (50, 64)
medium = (50, 200)
V10 = [k * 10 // 15 for k in range(16)]
V5 = [k * 5 // 15 for k in range(16)]
maps = [("V10", V10), ("V5", V5)]
slowly = ("retune", 200, 255, 0, 1)      # T 51,000 and the place's reset


def start(source, rate=quick, cut=None, target=8, tr=1, pr=0, deferred=0, mapping=0):
    return ("start", source, target, rate[0], rate[1], tr, pr, deferred, mapping, cut)


def recut(first, last):
    return ("recut", first, last)


def cell(tune, key, row, value, timer="A"):
    tune["tunes"][0]["timer" + timer][key][row] = value


def regs(rows, sets):
    out = {"r7": [56] + [-1] * (rows - 1)}
    for name, cells in sets.items():
        out[name] = [cells.get(k, -1) for k in range(rows)]
    return out


def v13(tune):
    """The tune in the form of version 13 (YMXS json.md 6.1, 6.7): each
    operation's fields at its row, the resets 1 or -1, a stop in `stop`
    and the mapping a column of the target's register."""
    one = tune["tunes"][0]
    for key in [k for k in one if k.startswith("timer")]:
        old = one[key]
        rows = len(old["shape"])
        new = {k: [-1] * rows for k in ("source", "target", "prescaler", "count",
                                         "timerReset", "placeReset", "deferred",
                                         "first", "last", "stop")}
        mapping = {}
        target = None
        for i, shape in enumerate(old["shape"]):
            fields = {0: ("source", "target", "prescaler", "count", "timerReset",
                          "placeReset", "deferred", "first", "last"),
                      1: ("prescaler", "count", "timerReset", "placeReset"),
                      4: ("first", "last")}.get(shape, ())
            for f in fields:
                if f not in old:
                    continue
                v = old[f][i]
                new[f][i] = -1 if f in ("timerReset", "placeReset", "deferred") \
                    and v == 0 else v
            if shape == 0:
                target = old["target"][i]
            if shape in (0, 3) and "mapping" in old:
                m = old["mapping"][i]
                m = m[0] if isinstance(m, list) else m
                mapping.setdefault("r%d" % target, [-1] * rows)[i] = m
            if shape == 2:
                new["stop"][i] = 1
        if mapping:
            new["mapping"] = mapping
        one[key] = {k: v for k, v in new.items() if k == "mapping" or any(c != -1 for c in v)}
    if not one.get("transformations"):
        one["transformations"] = []
    tune["version"] = 13


def s3(tune):
    v13(tune)
    tune["tunes"][0]["timerA"]["mapping"]["r8"][1] = 0   # a remap in the reset's row


def s4(tune):
    v13(tune)
    a = tune["tunes"][0]["timerA"]
    for key, value in (("prescaler", 200), ("count", 255), ("timerReset", 1),
                       ("placeReset", 1)):
        a.setdefault(key, [-1] * 12)[1] = value          # the recut's row resets


def s9(tune):
    v13(tune)
    a = tune["tunes"][0]["timerA"]
    for key in ("prescaler", "count", "timerReset"):     # the select kept
        a[key][1] = -1


def k1(tune):
    v13(tune)
    tune["tunes"][0]["timerA"]["count"][0] = -1         # the host's count


def k2(tune):
    v13(tune)
    a = tune["tunes"][0]["timerA"]
    a["count"][0] = 100                                 # a count alone
    a["count"][1] = -1                                  # the start keeps it


def sync(column):
    def edit(tune):
        v13(tune)
        tune["tunes"][0]["syncs"] = {"a": column}
    return edit


cases = [
    ("s1 a remap between two transformations after the halt", [fall], {
        "A": {0: start(1, cut=(0, 2), mapping=[1]), 1: ("remap", [2]), 2: slowly,
              5: ("stop",)}}, maps),
    ("s2 a remap from the identity after the halt", [fall], {
        "A": {0: start(1, cut=(0, 2)), 1: ("remap", [1]), 2: slowly, 5: ("stop",)}}, maps[:1]),
    ("s12 a remap from the identity after the halt of a start after a loop", [fall, loop], {
        "A": {0: start(2, pr=1), 2: start(1, cut=(0, 2)), 3: ("remap", [1]), 4: slowly,
              7: ("stop",)}}, maps[:1]),
    ("s13 a recut of a source of two columns after the halt", [tones], {
        "A": {0: start(1, target=15, pr=1), 2: recut(5, 9), 3: slowly, 6: ("stop",)}}),
    ("s14 a recut of a source of two columns after the halt, the place kept", [tones], {
        "A": {0: start(1, target=15), 2: recut(5, 9), 3: slowly, 6: ("stop",)}}),
    ("k1 a first start that keeps the host's count", [fall], {
        "A": {0: start(1, tr=0), 3: slowly, 6: ("stop",)}}, k1),
    ("k2 a count alone before a first start that keeps it", [fall], {
        "A": {1: start(1, (50, 100), tr=0), 3: ("remap", [1]), 4: slowly, 7: ("stop",)}},
     maps[:1], k2),
    ("k3 a first start under a cut outside place 0", [fall], {
        "A": {0: start(1, cut=(5, 9)), 2: ("remap", [1]), 3: slowly, 6: ("stop",)}},
     maps[:1]),
    ("k4 a start under a cut outside the place a halt left", [fall], {
        "A": {0: start(1, cut=(0, 2), pr=1), 1: start(1, cut=(5, 9)), 3: ("remap", [1]),
              4: slowly, 7: ("stop",)}}, maps[:1]),
    ("k5 a start under a cut inside the place a halt left", [fall], {
        "A": {0: start(1, cut=(0, 2), pr=1), 1: start(1, cut=(1, 9)), 3: ("remap", [1]),
              4: slowly, 7: ("stop",)}}, maps[:1]),
    ("k6 a select before the first start", [fall], {
        "A": {0: ("retune", 50, 64, 1, 0), 2: start(1), 4: ("remap", [1]), 5: slowly,
              8: ("stop",)}}, maps[:1]),
    ("k9 a slow select before the first start", [fall], {
        "A": {0: ("retune", 200, 255, 1, 0), 2: start(1), 4: ("remap", [1]), 5: slowly,
              8: ("stop",)}}, maps[:1]),
    ("k7 a stop before the first start", [fall], {
        "A": {0: ("stop",), 1: start(1), 3: ("remap", [1]), 4: slowly, 7: ("stop",)}},
     maps[:1]),
    ("k8 a recut of a counted source after the halt, the place kept", [high], {
        "A": {0: start(1, target=0), 2: recut(5, 9), 3: slowly, 6: ("stop",)}},
     regs(12, {"r1": {0: 1}})),
    ("n8 a deferred start on the halted timer, without a cut", [fall], {
        "A": {0: start(1), 2: start(1, (200, 255), pr=1, deferred=1), 7: ("stop",)}},
     "whole"),
    ("n10 a sync of voice A after the halt, without a cut", [fall], {
        "A": {0: start(1, target=0), 7: ("stop",)}},
     regs(12, {"r0": {0: 40, 3: 60}, "r1": {0: 1, 3: 1}}),
     sync([0, 0, 0, 1, 0, 1, 0, 0, 0, 0, 0, 0]), "whole"),
    ("n11 a select on the halted timer of a target of a sync, without a cut", [tones], {
        "A": {0: start(1, target=25), 3: ("retune", 200, 255, 0, 0), 7: ("stop",)}},
     sync([0] * 12), "whole"),
    ("s3 a remap in a row that resets the timer after the halt", [fall], {
        "A": {0: start(1, cut=(0, 2), mapping=[1]), 1: ("retune", 200, 255, 1, 1),
              5: ("stop",)}}, maps[:1], s3),
    ("s4 a recut in a row that resets the timer after the halt", [fall], {
        "A": {0: start(1, cut=(0, 2)), 1: recut(5, 9), 5: ("stop",)}}, s4),
    ("s5 a recut of cnt after the halt of the whole table", [fall], {
        "A": {0: start(1), 2: recut(5, 9), 3: slowly, 6: ("stop",)}}),
    ("s6 a recut of cnt after the halt, then the place's reset", [fall], {
        "A": {0: start(1, cut=(0, 2)), 1: recut(5, 9), 2: slowly, 5: ("stop",)}}),
    ("s7 a recut through a mapping after the halt", [fall], {
        "A": {0: start(1, mapping=[1]), 2: recut(5, 9), 3: slowly, 6: ("stop",)}}, maps[:1]),
    ("s15 a recut after the halt of a lookup kind remapped to the identity", [fall], {
        "A": {0: start(1, medium, mapping=[1]), 1: recut(5, 15), 2: ("remap", 0),
              4: recut(5, 9), 5: slowly, 8: ("stop",)}}, maps[:1]),
    ("s8 a deferred start on the halted timer", [fall], {
        "A": {0: start(1, cut=(0, 2)), 1: start(1, (200, 255), pr=1, deferred=1),
              6: ("stop",)}}),
    ("s9 copy from frame on the halted timer, the select kept", [fall], {
        "A": {0: start(1, cut=(0, 2)), 1: start(0, cut=(0, 0)), 6: ("stop",)}},
     regs(12, {"r8": {1: 7, 2: 9, 3: 11, 4: 13}}), s9, "copies"),
    ("s10 a sync of voice A after the halt of a source on its period", [fall], {
        "A": {0: start(1, cut=(0, 2), target=0), 6: ("stop",)}},
     regs(12, {"r0": {0: 40, 2: 60}, "r1": {0: 1, 2: 1}}),
     sync([0, 0, 1, 0, 1, 0, 0, 0, 0, 0, 0, 0])),
    ("s11 a select on the halted timer of a target of a sync", [tones], {
        "A": {0: start(1, target=25), 3: ("retune", 200, 255, 0, 0), 7: ("stop",)}},
     sync([0] * 12)),
]
out = os.path.join(W, 'v40', 'tunes', 'a28')
if wanted:
    cases = [c for c in cases if c[0].split()[0] in wanted]
for title, sources, timers, *more in cases:
    through = next((one for one in more if isinstance(one, list)), None)
    registers = next((one for one in more if isinstance(one, dict)), None)
    edit = next((one for one in more if callable(one)), None)
    copies = "copies" in more
    tune = t.effects_tune(title, 12, sources, timers, registers=registers,
                          cuts="whole" not in more, transformations=through, copies=copies)
    if edit:
        edit(tune)
    name = title.split()[0]
    try:
        at, version = t.built(name, tune, checked=False)
    except BaseException as e:      # the converter's message
        print(name, "not built:", str(e)[:300])
        continue
    shutil.copy(at, os.path.join(out, name + '.ymxr'))
    with open(os.path.join(out, name + '.json'), 'w') as f:
        json.dump(tune, f)
    shutil.rmtree(os.path.dirname(at), ignore_errors=True)
    print(title, version)
