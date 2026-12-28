"""The tunes with pitch sources that the rig plays (test_ymxr.py).

written_tunes has the tunes that are written out here, and random_tune makes
one from random numbers. Each is a YMXS structure (YMXS, SPEC.md 3.10,
json.md), of version 17 if a timer has a level part or a shape part, and of
version 16 otherwise. ymxs-to-ymxr converts it to a tune file of version 17,
or of version 18 if a pitch source has a cut or a deferred start (SPEC.md
3.7).

In a random tune, one to four timers run pitch sources and sources on other
targets after each other. Beside them the rows set registers and sync
voices. A start can have a mapping or a cut, can be deferred, and can start
copy from frame. In more than half of the tunes a pitch source can also have
a cut, and a later row can change it. In half of these a start can also be
deferred to a pitch source or from one. In one tune of three the pitch
sources have a level part, and those for pitchBuzzer a shape part, which
later rows change. A timer can be claimed and restored.
"""

WRITER = "68k/test/emu/pitch_tunes.py"

# The order of the fields of a tune and of a timer (YMXS, json.md 3, 6).
TUNE = ("title", "composer", "writer", "rate", "rows", "repeat", "sources", "transformations",
        "toneScale", "buzzerScale", "detunes", "registers", "syncs", "syncSteps",
        "timerA", "timerB", "timerC", "timerD")
TIMER = ("source", "target", "prescaler", "count", "timerReset", "placeReset", "deferred",
         "mapping", "first", "last", "note", "detune", "stop", "claimRestore")

# The scale of the written tunes: 128 entries an octave, from the period 4,095
# up.
SCALE = {"period": 4095 * 65536, "octave": 128}

# The columns of a mapping in their order (YMXS, json.md 6.7).
MAPPING = ["r%d" % register for register in range(14)] + ["level", "shape"]

# The number of values that each register can have.
VALUES = (256, 16, 256, 16, 256, 16, 32, 64, 32, 32, 32, 256, 256, 16)

# Targets by their number (YMXS, SPEC.md 2.1).
PITCH_TONE, PITCH_BUZZER, TONE, ENVELOPE, SYNC_TONE = 31, 34, 14, 20, 25


def structure(tune):
    """A structure with one tune, whose fields are in their order. A level part
    and a shape part need version 17 (YMXS, json.md 2.1)."""
    maps = [tune[key].get("mapping", {}) for key in TUNE if key[:5] == "timer" and key in tune]
    version = 17 if any("level" in one or "shape" in one for one in maps) else 16
    return {"format": "ymxs", "version": version,
            "tunes": [{key: tune[key] for key in TUNE if key in tune}]}


def columns(rows, timer):
    """The columns of a timer. timer has a dictionary from a row to a value for
    each. A column without a value is left out, and a mapping has a column
    for each of its parts."""
    def column(by_row):
        return [by_row.get(row, -1) for row in range(rows)]
    return {key: {name: column(timer[key][name]) for name in MAPPING if timer[key].get(name)}
            if key == "mapping" else column(timer[key]) for key in TIMER if timer.get(key)}


def written(title, rows, sources, detunes, timers, repeat=0, registers=None, maps=()):
    """A tune that is written out. sources has the values of each source, all
    of which repeat from row 0, detunes the entries of each detune, and maps
    those of each transformation."""
    tune = {"title": title, "composer": "", "writer": WRITER, "rate": 50, "rows": rows,
            "repeat": repeat, "transformations": [
                {"name": "transformation %d" % n, "entries": entries}
                for n, entries in enumerate(maps, 1)],
            "toneScale": SCALE, "buzzerScale": SCALE,
            "sources": [{"name": "source %d" % n, "repeat": 0, "values": values}
                        for n, values in enumerate(sources, 1)],
            "detunes": [{"name": "detune %d" % n, "entries": entries}
                        for n, entries in enumerate(detunes, 1)],
            "registers": {name: columns(rows, {"note": by_row})["note"]
                          for name, by_row in (registers or {"r7": {0: 56}}).items()}}
    tune.update(("timer" + letter, columns(rows, timer)) for letter, timer in timers.items())
    return structure(tune)


def started(source, target, note, detune=1, prescaler=50, count=61):
    """The columns of a timer with a start in row 0. The default rate is 806
    ticks a second, about 16 in a frame."""
    return {"source": {0: source}, "target": {0: target}, "prescaler": {0: prescaler},
            "count": {0: count}, "timerReset": {0: 1}, "placeReset": {0: 1},
            "note": {0: note}, "detune": {0: detune}}


def written_tunes():
    """The tunes that are written out, each as (title, structure):

    - three voices whose notes and detunes change, in rows with a coarse bit
      of 1 and of 0
    - sources with one level, of which only row 0 has writes
    - sources of 64 rows and of 16 levels, and one of 64 rows for pitchBuzzer
    - starts that keep the place, from a source of one length to one of
      another
    - stops, changes of the rate, place resets, and starts between a pitch
      source and a source of volumes
    - one source on two timers, at the first and the last notes of the scale
    - cuts of the three kinds of sources: starts under a cut, and changes to a
      cut that has the row at the place and to one that does not, to a cut of
      one row, to the same rows and to rows of one level
    - deferred starts to and from the three kinds of sources: between two notes
      of one source, between two sources, under a cut, from a cut of one row,
      and to and from a source of volumes. Some wait for several frames, in
      which another start replaces them, a stop or a start drops them, or a row
      resets the place, changes the rate or changes the mapping of the volumes
      that run
    - level parts and shape parts: changes of one alone, with a note, a cut, a
      rate or a reset, and to a part with the same values. They come under a
      cut of one level, after a deferred start, and before a start that uses
      the kept part"""
    wave = [0, 1, 2, 3, 3, 2, 1, 0]
    flat = [0] * 16
    even = [3 * level for level in range(16)]
    wide = [16 * level for level in range(16)]
    down = [-48 + 6 * level for level in range(16)]

    def melody(first, steps, every):
        return {every * k: first + step for k, step in enumerate(steps)}

    voices = {"A": started(1, 31, 512), "B": started(2, 32, 640, 2, count=77),
              "D": started(3, 33, 700, 3, count=93)}
    voices["A"].update(note=melody(512, (0, 32, 41, 74, 75, 76, 128, 0), 3),
                       detune={row: 1 + row // 2 % 4 for row in range(0, 24, 2)})
    voices["B"].update(note=melody(640, (0, 1, 2, 3, 2, 1, 0, -1, -2, 60, 61, 62), 2),
                       detune={0: 2, 11: 3, 17: 2})
    voices["D"].update(note=melody(700, (0, 96, 192, 100), 6), detune={0: 3, 5: 1, 6: 4, 7: 3})
    level = {"A": started(1, 31, 512), "B": started(2, 32, 511), "C": started(3, 34, 300)}
    for timer in level.values():
        timer["note"].update({row: timer["note"][0] + away for row, away in (
            (2, 1), (4, -1), (5, 0), (7, 128), (8, 127), (11, 5))})
    level["A"]["placeReset"][6] = 1
    level["C"]["detune"].update({3: 2, 9: 1})
    long = {"A": started(1, 31, 600, prescaler=64), "D": started(2, 34, 420, 2)}
    long["A"].update(note=melody(600, (0, 7, 14, -40), 5), detune={0: 1, 8: 2, 12: 1})
    long["D"].update(note=melody(420, (0, 3, 6, 60), 4), detune={0: 2, 6: 1})
    keep = {"B": started(1, 32, 560)}
    keep["B"].update(source={2 * k: s for k, s in enumerate((1, 2, 3, 4, 5, 1, 3, 2))},
                     note=melody(560, (0, 10, 20, 30, 40, 50, 60, 70), 2),
                     detune={0: 1, 6: 2, 13: 1})
    mixed = {"C": started(1, 31, 480)}
    mixed["C"].update(
        source={0: 1, 4: 2, 7: 1, 12: 3, 16: 1}, target={4: 8, 7: 31, 0: 31, 12: 34, 16: 31},
        prescaler={0: 50, 2: 64, 4: 50, 7: 100, 12: 50, 16: 50},
        count={0: 61, 2: 70, 4: 90, 7: 40, 12: 61, 16: 80},
        timerReset={0: 1, 7: 1, 9: 1, 16: 1}, placeReset={0: 1, 4: 1, 7: 1, 8: 1, 12: 1, 16: 1},
        stop={6: 1, 14: 1}, note={0: 480, 3: 500, 7: 520, 8: 521, 12: 300, 16: 480},
        detune={0: 1, 7: 2, 9: 1, 12: 1, 16: 1})
    ends = {"A": started(1, 31, 64), "B": started(1, 33, 1400, count=99)}
    ends["A"].update(note=melody(64, (0, 1376, 1, 1375), 2), detune={0: 1, 5: 2})
    ends["B"].update(note=melody(1400, (0, -1300, 40, -1336), 2), detune={0: 1, 3: 2})
    parts = {"A": started(1, 31, 512), "B": started(2, 32, 620, count=70),
             "D": started(3, 34, 300, 2, count=83)}
    parts["A"].update(first={0: 2, 3: 0, 5: 4, 8: 1, 10: 7, 12: 3, 15: 3, 18: 0, 20: 2},
                      last={0: 5, 3: 5, 5: 7, 8: 1, 10: 7, 12: 4, 15: 4, 18: 7, 20: 5},
                      note={0: 512, 2: 513, 5: 530, 9: 600, 13: 601, 15: 590, 21: 512},
                      detune={0: 1, 4: 2, 11: 3, 16: 1}, placeReset={0: 1, 6: 1, 12: 1})
    parts["B"].update(source={0: 2, 6: 1, 11: 2, 17: 4}, target={0: 32}, count={0: 70, 6: 90},
                      placeReset={0: 1}, first={0: 1, 4: 2, 6: 3, 11: 0, 17: 1, 19: 0},
                      last={0: 3, 4: 5, 6: 6, 11: 2, 17: 2, 19: 3},
                      note={0: 620, 4: 625, 8: 640, 11: 500, 17: 505, 18: 506})
    parts["D"].update(first={0: 1, 4: 0, 7: 3, 11: 3, 14: 0}, last={0: 4, 4: 2, 7: 3, 11: 5, 14: 5},
                      note={0: 300, 2: 301, 9: 340, 16: 300}, detune={0: 2, 5: 1, 12: 2})
    waits = {"A": started(1, 31, 512), "B": started(1, 32, 640, prescaler=200, count=180),
             "D": started(3, 34, 300, 2, count=83), "C": started(6, 10, 0, prescaler=200, count=99)}
    waits["A"].update(
        source={0: 1, 2: 1, 4: 2, 6: 1, 8: 1, 10: 1, 12: 5, 14: 2, 17: 1, 20: 1, 23: 2},
        target={0: 31, 12: 8, 14: 31}, count={0: 61, 4: 90, 8: 40, 12: 61, 17: 77},
        timerReset={0: 1, 6: 1, 14: 1}, placeReset={row: 1 for row in (0, 2, 6, 12, 14, 20)},
        deferred={row: 1 for row in (2, 4, 6, 8, 10, 12, 14, 17, 20, 23)},
        note={0: 512, 2: 540, 4: 600, 6: 512, 8: 530, 10: 700, 14: 512, 17: 513, 19: 520, 20: 640,
              23: 480}, detune={0: 1, 4: 2, 10: 3, 14: 1, 23: 2},
        first={0: 0, 4: 0, 6: 2, 8: 3, 10: 0, 12: 0, 14: 0, 17: 1, 20: 5, 23: 0},
        last={0: 7, 4: 5, 6: 5, 8: 3, 10: 7, 12: 2, 14: 5, 17: 4, 20: 7, 23: 5})
    waits["B"].update(
        source={0: 1, 1: 1, 2: 1, 14: 2, 15: 4, 26: 1, 27: 1, 30: 2, 31: 1},
        target={0: 32}, prescaler={0: 200, 3: 200, 4: 100, 5: 100, 14: 200},
        count={0: 180, 3: 180, 4: 250, 14: 160, 26: 99},
        timerReset={0: 1, 3: 1, 26: 1}, placeReset={0: 1, 1: 1, 5: 1, 15: 1, 26: 1, 31: 1},
        deferred={1: 1, 2: 1, 14: 1, 15: 1, 27: 1, 31: 1}, stop={29: 1},
        note={0: 640, 1: 650, 2: 660, 12: 670, 14: 600, 15: 610, 26: 640, 27: 641, 30: 500, 31: 502},
        detune={0: 1, 2: 2, 14: 3, 26: 1})
    waits["D"].update(
        source={0: 3, 3: 3, 8: 7, 13: 3, 18: 3}, deferred={3: 1, 8: 1, 13: 1, 18: 1},
        placeReset={0: 1, 8: 1}, first={0: 0, 3: 1, 8: 2, 13: 3, 18: 0},
        last={0: 5, 3: 4, 8: 2, 13: 5, 18: 5},
        note={0: 300, 3: 310, 8: 320, 13: 330, 16: 340, 18: 300}, detune={0: 2, 8: 1, 18: 2})
    waits["C"].update(
        source={0: 6, 3: 1, 14: 6, 24: 1}, target={0: 10, 3: 33, 14: 10, 24: 33},
        placeReset={0: 1, 3: 1, 14: 1, 24: 1}, deferred={3: 1, 14: 1, 24: 1},
        note={3: 512, 12: 520, 24: 515}, detune={3: 1, 24: 2},
        mapping={"r10": {0: 1, 4: 2, 5: 0, 14: 2, 25: 1}})
    # Transformation 1 has one level for two, 2 has the level above, 3 has
    # other shapes and another order of the levels, and 4 is the identity.
    maps = [[level // 2 for level in range(16)], [min(level + 1, 15) for level in range(16)],
            [value ^ 2 for value in range(16)], list(range(16))]
    through = {"A": started(1, 31, 512), "B": started(3, 9, 0, prescaler=200, count=99),
               "D": started(2, 34, 300, 2, count=83)}
    through["A"].update(
        source={0: 1, 12: 1, 20: 1}, deferred={12: 1, 20: 1}, placeReset={0: 1, 12: 1, 18: 1},
        prescaler={0: 50, 18: 50}, count={0: 61, 18: 70},
        note={0: 512, 4: 520, 12: 530, 20: 540}, detune={0: 1, 18: 2},
        first={0: 0, 6: 3, 10: 0, 12: 2, 20: 0}, last={0: 7, 6: 4, 10: 7, 12: 5, 20: 7},
        mapping={"level": {0: 0, 2: 1, 4: 2, 6: 1, 8: 2, 10: 4, 12: 1, 16: 0, 18: 2}})
    through["B"].update(
        source={0: 3, 5: 1, 15: 1}, target={0: 9, 5: 32}, prescaler={0: 200, 5: 50, 9: 64},
        count={0: 99, 5: 77, 9: 50}, timerReset={0: 1, 5: 1, 15: 1},
        placeReset={0: 1, 5: 1, 15: 1}, stop={11: 1}, note={5: 640, 15: 650},
        detune={5: 1}, mapping={"level": {3: 1, 9: 0, 13: 2}})
    through["D"].update(
        source={0: 2, 13: 2, 22: 2}, deferred={13: 1, 22: 1}, prescaler={0: 50, 8: 64},
        count={0: 83, 8: 60}, timerReset={0: 1, 10: 1}, placeReset={0: 1, 10: 1, 13: 1},
        note={0: 300, 4: 301, 13: 310, 22: 305}, detune={0: 2, 17: 1, 22: 2},
        first={0: 0, 6: 1, 13: 0, 19: 2, 22: 0}, last={0: 5, 6: 4, 13: 5, 19: 2, 22: 5},
        mapping={"level": {0: 0, 6: 3, 13: 0, 17: 1, 22: 0},
                 "shape": {0: 0, 2: 3, 4: 0, 6: 3, 8: 0, 10: 3, 13: 0, 17: 3, 19: 4, 20: 0}})
    return [
        ("three voices with a pitch source",
         written("three voices", 24, [wave, [0, 3, 6, 9, 12, 15], [15, 0]],
                 [flat, even, wide, down], voices)),
        ("pitch sources of one level",
         written("one level", 14, [[0], [2, 2, 2, 2], [[1, 10], [1, 14], [1, 8]]],
                 [even, flat], level)),
        ("pitch sources of 64 rows and of 16 levels",
         written("long", 20, [[(5 * row) % 16 for row in range(64)],
                              [[row % 8, (8, 10, 12, 14)[row % 4]] for row in range(64)]],
                 [even, wide], long)),
        ("a pitch source at the place of one before it",
         written("the place", 18, [wave, [1, 0, 1], list(range(16)), [2, 1, 0, 3, 1],
                                   [(3 * row) % 7 for row in range(33)]],
                 [even, wide], keep)),
        ("pitch sources after stops and beside other sources",
         written("stops", 20, [wave, [15, 12, 9, 6, 3, 0], [[0, 8], [4, 12], [2, 10]]],
                 [even, down], mixed)),
        ("one pitch source on two timers, at the ends of the scale",
         written("two timers", 8, [wave], [down, even], ends)),
        ("cuts of pitch sources",
         written("cuts", 24, [wave, [0, 3, 6, 9, 12, 15],
                              [[0, 8], [1, 12], [1, 10], [2, 14], [3, 8], [0, 10]], [2] * 6],
                 [even, wide, down], parts)),
        ("deferred starts of pitch sources",
         written("deferred starts", 36, [wave, [0, 3, 6, 9, 12, 15],
                                         [[0, 8], [1, 12], [1, 10], [2, 14], [3, 8], [0, 10]],
                                         [2] * 6, [15, 9, 4], [12, 10, 8, 6, 4, 2, 0, 1],
                                         [[2, 10], [0, 8], [3, 12], [1, 14]]],
                 [even, wide, down], waits,
                 maps=[[15 - level for level in range(16)], [level // 2 for level in range(16)]])),
        ("level parts and shape parts of pitch sources",
         written("parts", 26, [wave, [[0, 8], [1, 12], [1, 10], [2, 14], [3, 8], [0, 10]],
                               [15, 12, 9, 6, 3, 0]], [even, wide], through, maps=maps))]


def drawn(rng, weights):
    """A key of weights, each as often as its number there."""
    left = rng.random() * sum(weights.values())
    for key, weight in weights.items():
        left -= weight
        if left < 0:
            break
    return key


def random_sources(rng):
    """The sources of a random tune, and their numbers for each kind of start.
    The levels of a pitch source are 0 to 15, and for pitchBuzzer 0 to 7."""
    sources, pools = [], {}

    def add(kind, values, repeat):
        sources.append({"name": "%s %d" % (kind, len(sources) + 1), "repeat": repeat,
                        "values": values})
        pools.setdefault(kind, []).append(len(sources))
    for _ in range(rng.choice((1, 2, 2, 3))):
        count, levels = rng.choice((1, 2, 3, 4, 5, 8, 16, 32)), rng.choice((1, 2, 4, 16))
        add("pitch", [rng.randrange(levels) for _ in range(count)], 0)
    for _ in range(rng.choice((1, 2))):
        count, levels = rng.choice((1, 2, 4, 8)), rng.choice((1, 2, 8))
        add("buzzer", [[rng.randrange(levels), rng.choice((8, 10, 12, 14))]
                       for _ in range(count)], 0)
    for _ in range(3):
        count = rng.choice((1, 2, 3, 6, 20))
        add("volume", [rng.randrange(16) for _ in range(count)],
            rng.choice((0, None, rng.randrange(count))))
    for _ in range(2):
        count = rng.choice((1, 2, 4, 9))
        add("tone", [[rng.randrange(256), rng.randrange(16)] for _ in range(count)],
            rng.choice((0, 0, None, rng.randrange(count))))
    add("envelope", [[rng.randrange(256), rng.randrange(256)]
                     for _ in range(rng.choice((1, 2, 5)))], rng.choice((0, None)))
    return sources, pools


def random_detune(rng):
    """The entries of a random detune. A higher level is never at a lower
    pitch, and sometimes several levels are at the same one."""
    entries = sorted(rng.randint(-200, 200) for _ in range(16))
    if rng.random() < .3:
        entries = sorted(entries[level // rng.choice((2, 4))] for level in range(16))
    return entries


# The registers of a random tune in groups, by the number of a register. Each
# group belongs to one timer, so that two timers never write to one register
# (YMXS, SPEC.md 6, rule 2).
GROUPS = {"tone A": 0, "tone B": 2, "tone C": 4, "noise": 6, "mixer": 7, "volume A": 8,
          "volume B": 9, "volume C": 10, "envelope": 11}
# The targets on which a timer can start copy from frame, with their group.
COPIED = ((0, "tone A"), (7, "mixer"), (8, "volume A"), (11, "envelope"), (13, "envelope"),
          (14, "tone A"), (15, "tone B"), (18, "envelope"), (20, "envelope"), (21, "envelope"))


class RandomTimer:
    """A timer of a random tune: its columns, and what it runs.

    running is the group of what the timer runs: "pitch" for a pitch source,
    "other" for a source on another target, "once" for one that plays once,
    or None. The row in which a source that plays once ends is an estimate
    (YMXS, SPEC.md 6.4), so a row does not change such a source. A start
    after one of the other group resets the place. parted tells whether the
    pitch sources of the tune can have a cut, and waiting whether a start to
    one or from one can be deferred. As long as such a start can wait, a row
    leaves the note, the detune and the cut as they are (doc/ymxs.md)."""

    def __init__(self, rng, tune, pools, groups, parted, waiting):
        self.rng, self.tune, self.pools = rng, tune, pools
        # the row after the last one in which a deferred start can wait, the
        # rows of the last source, and whether the rate depends on the switch
        self.waiting, self.waits, self.length, self.open = waiting, 0, 0, False
        self.rows, self.repeat = tune["rows"], tune["repeat"]
        self.timer = {key: {} for key in TIMER}
        registers = [register for group, register in GROUPS.items() if group in groups]
        self.voices = [register // 2 for register in registers if register < 6]
        self.volumes = [register for register in registers if register in (6, 8, 9, 10)]
        self.copied = [target for target, group in COPIED if group in groups]
        buzzer = "envelope" in groups
        self.kinds = {kind: weight for kind, weight in (
            ("pitch", 6 * bool(self.voices)), ("buzzer", 2 * buzzer),
            ("volume", 2 * bool(self.volumes)), ("tone", 2 * bool(self.voices)),
            ("envelope", buzzer), ("copy", bool(self.copied)),
            ("sync", bool(self.voices and "syncs" in tune))) if weight}
        self.running, self.last, self.parted = None, None, parted
        # whether each start of the timer has a cut, and whether it can map a
        # volume
        self.cutting, self.mapped = rng.random() < .4, rng.random() < .5
        # A timer is claimed at init, or by a row: before the repeat row, or
        # with a restore in the same pass.
        self.claims = rng.choice(("inside", "before")) if rng.random() < .35 else None
        if self.claims and self.repeat == 0:
            self.claims = "inside"
        self.claimed = self.claims is None
        # whether a start came at or after the repeat row, the lowest number
        # of rows of the started sources, the rows with a recut, and the
        # starts and changes of a pitch source, for the parts
        self.looped, self.shortest, self.recuts, self.pitches = False, 256, [], []

    def rate(self, row):
        """Sets a rate of at most 2,500 ticks a second. In a tune with
        deferred starts of pitch sources it is mostly at least 300, because
        such a start waits for the last row."""
        by = self.rng.choice((50, 64, 100, 200))
        lowest = min(2457600 // (by * 2500) + 2, 255)
        highest = 2457600 // (by * 300) if self.waiting and self.rng.random() < .8 else 255
        self.timer["prescaler"][row] = by
        self.timer["count"][row] = 0 if self.rng.random() < .04 \
            else self.rng.randint(lowest, min(highest, 255))
        self.open = False

    def waited(self, row):
        """The row after the last one in which a start that this row defers
        can wait. It waits for the ticks of the rows of the source and one
        more, at the rate before the row."""
        def kept(column):
            return self.timer[column][max(at for at in self.timer[column] if at < row)]
        steps = (self.length + 2) * kept("prescaler") * (kept("count") or 256)
        return max(row, self.waits) + 2 + steps * self.tune["rate"] // 2457600

    def note(self, row, kind):
        scale = self.tune["buzzerScale" if kind == "buzzer" else "toneScale"]
        self.timer["note"][row] = self.rng.randint(200, 200 + 3 * scale["octave"])
        self.timer["detune"][row] = self.rng.randint(1, len(self.tune["detunes"]))

    def map_volume(self, row, register):
        """Sets the mapping of a volume, and that of the others to the
        identity."""
        for one in (8, 9, 10):
            self.timer["mapping"].setdefault("r%d" % one, {})[row] = \
                self.rng.randint(0, len(self.tune["transformations"])) if one == register else 0

    def start(self, row):
        """Starts a source that the registers of this timer allow."""
        rng, timer = self.rng, self.timer
        kind = drawn(rng, self.kinds)
        source = 0 if kind == "copy" else rng.choice(self.pools["tone"] + [0]) \
            if kind == "sync" else rng.choice(self.pools[kind])
        target = {"pitch": lambda: PITCH_TONE + rng.choice(self.voices),
                  "buzzer": lambda: PITCH_BUZZER, "envelope": lambda: ENVELOPE,
                  "volume": lambda: rng.choice(self.volumes),
                  "tone": lambda: TONE + rng.choice(self.voices),
                  "sync": lambda: SYNC_TONE + rng.choice(self.voices),
                  "copy": lambda: rng.choice(self.copied)}[kind]()
        group = "pitch" if kind in ("pitch", "buzzer") else "other"
        timer["source"][row], timer["target"][row] = source, target
        self.rate(row)
        if rng.random() < .8:
            timer["timerReset"][row] = 1
        # the first start at or after the repeat row comes with one place in
        # the first pass and with another one in the loop
        again = self.repeat is not None and row >= self.repeat and not self.looped
        self.looped = self.looped or again
        if rng.random() < .6 or self.last != group or again:
            timer["placeReset"][row] = 1
        count = len(self.tune["sources"][source - 1]["values"]) if source else 1
        self.shortest = min(self.shortest, count)
        cut = 0, count - 1
        waits = self.waiting and self.running in ("pitch", "other") and kind != "sync" \
            and "pitch" in (group, self.last) and rng.random() < .5
        until = self.waited(row) if waits else 0
        waits = waits and (self.repeat is None or until <= self.rows)
        if waits:
            timer["deferred"][row] = 1
        self.waits, self.length = until if waits else 0, count
        if group == "pitch":
            self.kind = kind
            self.note(row, kind)
            self.pitches.append((row, kind, True))
            if self.cutting and self.parted and rng.random() < .7:
                cut = sorted((rng.randrange(count), rng.randrange(count)))
        else:
            if not waits and self.last == "other" and self.running == "other" \
                    and kind != "sync" and rng.random() < .25:
                timer["deferred"][row] = 1
            if self.mapped:
                self.map_volume(row, target if kind in ("volume", "copy") else None)
            if self.cutting and kind != "sync" and rng.random() < .6:
                cut = sorted((rng.randrange(count), rng.randrange(count)))
        if self.cutting:
            timer["first"][row], timer["last"][row] = cut
        self.running = self.last = group
        self.open = waits
        if source and self.tune["sources"][source - 1]["repeat"] is None:
            self.running = "once"

    def change(self, row):
        """Changes the note, the detune or both, and sometimes more. With a
        cut, the note and the detune can stay."""
        rng, timer = self.rng, self.timer
        self.note(row, self.kind)
        self.pitches.append((row, self.kind, False))
        if self.cutting and self.parted and rng.random() < .4:
            self.recuts.append(row)
            if rng.random() < .4:
                del timer["note"][row], timer["detune"][row]
                return
        if rng.random() < .2:
            del timer["note"][row]
        elif rng.random() < .2:
            del timer["detune"][row]
        if rng.random() < .15:
            timer["placeReset"][row] = 1
        if self.open or rng.random() < .15:
            self.rate(row)

    def play(self, row):
        """Does what this timer does in a row."""
        rng, timer = self.rng, self.timer
        inside = self.claims == "inside"
        if not self.claimed:
            looping = self.repeat is None or row >= self.repeat
            if inside and looping and rng.random() < .4 or not inside and (
                    rng.random() < .3 or self.repeat is not None and row == self.repeat - 1):
                timer["claimRestore"][row] = 1
                self.claimed = True
        if not self.claimed or not self.kinds:
            return
        at = rng.random()
        if row == self.repeat and at > .2:
            at = 0                      # most often a start in the repeat row
        if at < .16 or row == 0 or self.running is None and at < .5:
            self.start(row)
        elif self.running == "pitch" and at < .5:
            if row >= self.waits:
                self.change(row)
        elif self.running == "once" and at < .72 or self.running is None:
            pass
        elif at < .56:
            self.rate(row)
            if rng.random() < .3:
                timer["timerReset"][row] = 1
        elif at < .60:
            if self.open:
                self.rate(row)
            timer["placeReset"][row] = 1
        elif self.running == "other" and self.mapped and at < .66:
            timer["mapping"].setdefault("r%d" % rng.choice((8, 9, 10)), {})[row] = \
                rng.randint(0, len(self.tune["transformations"]))
        elif self.running == "other" and self.cutting and at < .72:
            if row >= self.waits:
                self.recuts.append(row)
        elif at < .78:
            timer["stop"][row] = 1
            self.running = None
        last = row == self.rows - 1 and self.repeat is not None
        if inside and (last or rng.random() < .12):
            timer["claimRestore"][row] = 3 if timer["claimRestore"].get(row) == 1 else 2
            self.claimed, self.running = False, None

    def play_all(self):
        """Plays the rows. A recut is inside every source that the timer has
        started."""
        for row in range(self.rows):
            self.play(row)
        for row in self.recuts:
            self.timer["first"][row], self.timer["last"][row] = sorted(
                (self.rng.randrange(self.shortest), self.rng.randrange(self.shortest)))

    def map_pitches(self, tones, every):
        """Sets the level part and on pitchBuzzer the shape part, at most of
        the starts and half of the changes of a pitch source. The note and
        the detune of such a change can then stay. tones has the numbers of
        the level parts for a tone, and every the numbers for the rest."""
        rng, timer = self.rng, self.timer
        for row, kind, starts in self.pitches:
            sets = [part for part in ("level", "shape")[:1 + (kind == "buzzer")]
                    if rng.random() < (.9 if starts else .5)]
            for part in sets:
                timer["mapping"].setdefault(part, {})[row] = rng.choice(
                    every if kind == "buzzer" else tones)
            if sets and not starts and rng.random() < .4:
                for value in (timer["note"], timer["detune"]):
                    value.pop(row, None)


def random_tune(rng, title):
    """A random tune of 12 to 40 rows on one to four timers, as a structure.
    rng is a generator of the rig, whose numbers do not depend on the version
    of Python. The converter does not write each of these tunes. It rejects
    one, for example, in which a row changes the note of a source that runs
    in only one of the two passes (doc/ymxs.md)."""
    rows, parted = rng.randint(12, 40), rng.random() < .6
    waiting = parted and rng.random() < .5
    repeat = rng.choice((None, 0, rng.randrange(rows), rng.randrange(rows)))
    sources, pools = random_sources(rng)
    tune = {"title": title, "composer": "", "writer": WRITER, "rate": 50, "rows": rows,
            "repeat": repeat, "sources": sources,
            "detunes": [{"name": "detune %d" % n, "entries": random_detune(rng)}
                        for n in range(rng.randint(2, 6))],
            "transformations": [{"name": "transformation %d" % n,
                                 "entries": [rng.randrange(16) for _ in range(16)]}
                                for n in range(3)],
            "toneScale": {"period": rng.randint(3000 * 65536, 4095 * 65536),
                          "octave": rng.choice((128, 256, 512, 1024))},
            "buzzerScale": {"period": rng.randint(200 * 65536, 3000 * 65536),
                            "octave": rng.choice((128, 512, 1024))}, "registers": {}}
    often = rng.choice((.03, .1, .2))
    for register, values in enumerate(VALUES):
        if rng.random() < .7:
            tune["registers"]["r%d" % register] = [
                rng.randrange(values) if rng.random() < (.7 if row == 0 else often) else -1
                for row in range(rows)]
    if rng.random() < .6:
        syncs, steps = {}, {}
        for voice in "abc":
            if rng.random() < .7:
                syncs[voice] = [int(rng.random() < .2) for _ in range(rows)]
                if rng.random() < .5:
                    steps[voice] = [
                        rng.randint(1, 16) if row in (0, repeat) or rng.random() < .15 else -1
                        for row in range(rows)]
        tune.update({key: one for key, one in (("syncs", syncs), ("syncSteps", steps)) if one})
    letters = rng.sample("ABCD", rng.choice((1, 2, 2, 3, 4)))
    owners = {group: rng.choice(letters) for group in GROUPS}
    # each timer has a group with a pitch target
    owners.update(zip(rng.sample(("tone A", "tone B", "tone C", "envelope"), len(letters)),
                      letters))
    timers = {}
    for letter in letters:
        timers[letter] = RandomTimer(
            rng, tune, pools, [g for g, one in owners.items() if one == letter], parted, waiting)
        timers[letter].play_all()
    # The parts are drawn last, so the other draws are the same with them and
    # without them. Two transformations keep the order of the levels, because
    # the player has one order for those of a tone (SPEC.md 3.7).
    if rng.random() < 1 / 3:
        tune["transformations"] += [
            {"name": "transformation %d" % n, "entries": sorted(
                rng.randrange(16) for _ in range(16))} for n in (3, 4)]
        for timer in timers.values():
            timer.map_pitches((0, 4, 5), range(6))
    for letter, timer in timers.items():
        tune["timer" + letter] = columns(rows, timer.timer)
    return structure({key: one for key, one in tune.items() if one or key[:5] != "timer"})
