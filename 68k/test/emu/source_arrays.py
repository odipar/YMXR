"""Checks arrays of sources (SPEC.md, "Proposal: arrays of sources"), under
emulation.

Usage: source_arrays.py [-framesN]

The Go tools make the files, because the Java reference does not read arrays.
There are two checks.

- The same tune with the flag -arrays and without it. It has 120 sources: tone
  periods with several numbers of rows, one source that plays once, volumes,
  and sources for a voice, for the envelope with its shape, and for the noise
  with a volume. Its rows start, retune and stop three timers, on changing
  targets, with a reset of the place and without one. The tune repeats from a
  third of its rows, and the check goes on after the repeat. Both files must
  write the same values to the chip in each frame and in each tick.
- A tune with 1,400 sources, more than a source column numbers. Its arrays are
  in groups with a room for the handlers in each. Each tick must write
  the fine value and then the coarse value of the row that the model below
  calculates from the tune.

After each run, every byte of the arrays outside the rooms must be the same as
in the file.
"""
import json
import os
import subprocess
import sys
import tempfile

from loaded_tunes import PLAYER, ROOT, VECTORS, Machine, alone, long, parts, word
from test_ymxr import Draws, effects_tune

MAGIC = b"YMXA"
ROOM = 448                      # the bytes of a room (arrays.go, RoomBytes)
VERSION = 12                    # of a bound tune with arrays
TIMERS = ((0, "A"), (1, "D"), (2, "B"))     # an effect and its timer


def tools(work):
    """Builds the two tools, and returns a function that runs one."""
    subprocess.run(["go", "build", "-o", work + os.sep, "./cmd/ymxs-to-ymxr",
                    "./cmd/ymxr-sndh"], cwd=os.path.join(ROOT, "go"), check=True)

    def run(name, *args, data=b""):
        done = subprocess.run([os.path.join(work, name), "-silent", *args], input=data,
                              capture_output=True)
        assert done.returncode == 0, "%s %s: %s" % (name, args, done.stderr.decode())
        return done.stdout
    return run


def signed(data, at):
    """The signed long at an offset."""
    return int.from_bytes(data[at:at + 4], "big", signed=True)


def period_source(rng, rows, coarse=None):
    """A source of tone periods, one [fine, coarse] for each row."""
    high = coarse or [rng.randint(0, 15) for _ in range(rows)]
    return [[rng.randint(0, 255), one] for one in high]


def mixed_tune(frames):
    """The tune of the first check."""
    rng, sources = Draws(41), []
    for i in range(80):
        sources.append(("tone", period_source(rng, (8, 16, 24, 32, 1)[i % 5]), 0))
    sources.append(("once", period_source(rng, 40), None))
    for i in range(19):
        sources.append(("volume", [rng.randint(0, 15) for _ in range((2, 16, 1)[i % 3])], 0))
    # sources 101 to 120: a voice, an envelope with its shape, and a noise with
    # a volume; the second value of a voice and of an envelope is the same in
    # many of them
    for i in range(20):
        rows = (4, 8, 12)[i // 3 % 3]
        kind, most = (("voice", (255, 15, 15)), ("buzzer", (255, 1, 15)),
                      ("noise", (31, 15)))[i % 3 if i < 18 else 0]
        sources.append((kind, [[rng.randint(0, high) for high in most]
                               for _ in range(rows)], 0))
    kinds = {kind: [n for n, source in enumerate(sources, 1) if source[0] == kind]
             for kind in ("tone", "once", "volume", "voice", "buzzer", "noise")}
    first = {"tone": 14, "once": 14, "volume": 8, "voice": 17, "buzzer": 21, "noise": 22}
    timers = {}
    for (_, letter), voice in zip(TIMERS, (0, 1, 2)):
        ops, running = {}, False
        for row in range(frames):
            kind = rng.random()
            if not running or kind < 0.6:
                # runs of one kind, so that a start over a source of the same
                # kind is the most common
                if not running or rng.random() < 0.3:
                    name = ("tone", "tone", "tone", "once", "volume", "voice", "noise",
                            "buzzer" if letter == "A" else "voice")[rng.randint(0, 7)]
                source = kinds[name][rng.randint(0, len(kinds[name]) - 1)]
                ops[row] = ("start", source, first[name] + voice * (name != "buzzer"), 200,
                            rng.randint(20, 90), int(rng.random() < 0.3),
                            int(rng.random() < 0.3), 0)
                running = True
            elif kind < 0.7:
                ops[row] = ("retune", 200, rng.randint(20, 90), 0, int(rng.random() < 0.5))
            elif kind < 0.75:
                ops[row], running = ("stop",), False
        timers[letter] = ops
    return effects_tune("arrays and other sources", frames, sources, timers,
                        repeat=frames // 3)


def large_tune(frames):
    """The tune of the second check."""
    rng = Draws(42)
    highs = [[rng.randint(0, 15) for _ in range(64)] for _ in range(30)]
    sources = [("tone", period_source(rng, 64, highs[i % 30]), 0) for i in range(1300)]
    sources += [("short", period_source(rng, 8), 0) for i in range(100)]
    left = list(range(1, 1401))
    timers = {}
    for (_, letter), voice in zip(TIMERS, (0, 1, 2)):
        timers[letter] = {}
    for row in range(frames):
        for (_, letter), voice in zip(TIMERS, (0, 1, 2)):
            # the first rows start every source once, the later ones any of them
            source = left.pop(0) if left else rng.randint(1, 1400)
            first = row == 0
            timers[letter][row] = ("start", source, 14 + voice, 200, rng.randint(40, 120),
                                   int(first or rng.random() < 0.1),
                                   int(first or rng.random() < 0.1), 0)
    return effects_tune("more sources than a column numbers", frames, sources, timers)


def expected(tune, frames, played):
    """Compares the ticks of the frames with the rows of the sources. Returns
    the number of ticks."""
    one = tune["tunes"][0]
    values = [source["values"] for source in one["sources"]]
    state = {VECTORS[effect]: [None, 0, 0] for effect, _ in TIMERS}
    count = 0
    for row in range(frames):
        for effect, letter in TIMERS:
            column = one["timer" + letter]
            now = state[VECTORS[effect]]
            now[0] = values[column["source"][row] - 1]
            now[1] = 0 if column["placeReset"][row] == 1 else now[1] % len(now[0])
            now[2] = 2 * (column["target"][row] - 14)
        log = played[row]
        for at, entry in enumerate(log):
            if not isinstance(entry, str):
                continue
            now = state[int(entry.split()[1], 16)]
            source, place, register = now
            fine, coarse = source[place]
            coarse |= 0x80 * (place == len(source) - 1)
            want = ((0x8800, register), (0x8802, fine), (0x8800, register + 1),
                    (0x8802, coarse))
            assert log[at + 1:at + 5] == want, "row %d, %s: a tick writes %s, and row %d of" \
                " its source is %s" % (row, entry, log[at + 1:at + 5], place, want)
            now[1] = (place + 1) % len(source)
            count += 1
    return count


def rooms(sndh):
    """The number of arrays in an SNDH file, and that of the rooms."""
    at, found, places = sndh.find(MAGIC, sndh.find(parts(sndh)[2])), 0, set()
    while at >= 0:
        found += 1
        room = signed(sndh, at + 12)
        if room:
            places.add(at + room)
        at = sndh.find(MAGIC, at + 4)
    return found, len(places)


def played(name, sndh, frames):
    """The frames of a tune. The arrays must be the same after the run, except
    for the rooms."""
    m = Machine()
    m.mu.mem_write(PLAYER, sndh)
    at, core, tune = parts(sndh)
    ring = m.ring(core, tune)
    _, advance = m.call(PLAYER + at, d0=1, a4=ring or 0)
    assert m.read(PLAYER + at + word(core, 24), 1)[0] & 1, "%s: the core's init fails" % name
    out = m.frames(PLAYER + at + 8, frames, advance if ring else 0, tune)
    rows, rooms = set(), set()
    header = sndh.find(MAGIC, sndh.find(tune))
    while header >= 0:
        members, first = word(sndh, header + 6), header + long(sndh, header + 8)
        low, high = (header + signed(sndh, header + at) for at in (16, 20))
        rows.update(range(header, first + (members << sndh[header + 24])), range(low, high + 1))
        room = header + signed(sndh, header + 12)
        if room != header:
            rooms.update(range(room, room + ROOM))
        header = sndh.find(MAGIC, header + 4)
    after = m.read(PLAYER, len(sndh))
    changed = sorted(at for at in rows - rooms if after[at] != sndh[at])
    assert not changed, "%s: the player writes %d bytes of the arrays, the first at %d" % (
        name, len(changed), changed[0])
    return out


def main():
    frames = next((int(a[len("-frames"):]) for a in sys.argv[1:]
                   if a.startswith("-frames")), 600)
    run = tools(tempfile.mkdtemp())
    tune = json.dumps(mixed_tune(frames)).encode()
    plain, arrays = run("ymxs-to-ymxr", data=tune), run("ymxs-to-ymxr", "-arrays", data=tune)
    files = [run("ymxr-sndh", data=one) for one in (plain, arrays)]
    assert word(parts(files[1])[2], 4) == VERSION, "the tune has no arrays"
    first = alone("the mixed tune", files[0], 3 * frames // 2)
    second = played("the mixed tune with arrays", files[1], 3 * frames // 2)
    for frame, (mine, other) in enumerate(zip(second, first)):
        assert mine == other, "frame %d writes %s with arrays, and %s without" % (
            frame, mine[:12], other[:12])
    ticks = sum(isinstance(one, str) for frame in first for one in frame)
    tune = large_tune(frames)
    file = run("ymxr-sndh", data=run("ymxs-to-ymxr", data=json.dumps(tune).encode()))
    count = expected(tune, frames, played("the large tune", file, frames))
    found, places = rooms(file)
    assert places > 1, "the arrays have %d rooms" % places
    print("arrays: %d frames and %d ticks as without arrays; 1400 sources in %d arrays and"
          " %d rooms, %d ticks write the rows of the model" % (len(first), ticks, found, places,
                                                              count))


if __name__ == "__main__":
    main()
