"""Checks an SNDH file whose core has the front of a set (BINARIES.md 3.5),
under emulation.

Usage: set_front.py [-framesN] [flag ...]

ymxr-sndh writes three files, with the flags in the arguments. The first has
the DTX3 tunes of the conformance kit at 50 Hz, whose tables need one reader
at several periods. The second has six synthetic tunes with two rates, of
which two are out of the reach of the ticks (source_sharing.py). Each has a
different sample, so the file has a room and the clock for mixed rates. The
third has a tune with a pitch source and a short period, whose state block is
smaller than that of the other tune.

The check calls the entries of the file. It compares the chip writes in the
frames of each subtune, including those of ticks, with the same tune alone
in an SNDH file on the full core. Every second init comes after an init
without an exit between them. After the last subtune, the bound tunes and
the shared sources in the file must be unchanged. The workspace is the last
part of the file, so a write past the end of the file is an error.
"""
import json
import os
import struct
import sys
import tempfile
from concurrent.futures import ThreadPoolExecutor

from unicorn import UC_HOOK_MEM_WRITE

from loaded_tunes import (HEADER, MFP_CLOCK, PLAYER, ROOT, VECTORS, Machine, alone, long, tool,
                          word)
from pitch_tunes import written_tunes
from source_sharing import source_sharing
from test_ymxr import Timers

FRONT = 256                     # bit 8 of the word of flags: the front


def far(work):
    """Writes the tune files of the six tunes. Returns their paths."""
    out = []
    whole = source_sharing(6000)
    for i, tune in enumerate(whole["tunes"]):
        sample = tune["sources"][0]
        sample["values"] = [(v * (i + 3) + n * i) & 255 for n, v in enumerate(sample["values"])]
        at = os.path.join(work, "far-%d.ymxr" % (i + 1))
        with open(at, "wb") as file:
            file.write(tool("ymxs-to-ymxr",
                            data=json.dumps(dict(whole, tunes=[tune])).encode()))
        out.append(at)
    return out


def pitched(work):
    """Writes the tune file of a tune with a pitch source, at a period of 32
    rows. Returns its path."""
    at = os.path.join(work, "pitch-32.ymxr")
    with open(at, "wb") as file:
        file.write(tool("ymxs-to-ymxr", "-dtx3", "-m32",
                        data=json.dumps(written_tunes()[0][1]).encode()))
    return at


def play(files, flags, count, pool):
    """Checks a set in one file. Returns the part of the last line for it."""
    sndh = tool("ymxr-sndh", *flags, *files)
    lone = list(pool.map(lambda file: tool("ymxr-sndh", "-carried", *flags, file), files))
    at = (word(sndh, 2) + 3) & ~1
    mixed = sndh[at + 12:at + 16] == b"YMXC"
    if mixed:
        at += word(sndh, at + 16)
    core = sndh[at:]
    table, room = long(core, 28), long(core, 44)
    assert word(core, 22) & FRONT, "the core of the set has no front"
    assert word(core, table) == len(files)
    tunes = [long(core, table + 2 + 4 * i) for i in range(len(files))]
    images = {tune + long(core, tune + 16) for tune in tunes}
    copied = sum(word(core, tune - 2) != 0 for tune in tunes)
    assert (copied > 0) == (room > 0)
    m = Machine()
    m.mu.mem_write(PLAYER, sndh)
    past = []
    m.mu.hook_add(UC_HOOK_MEM_WRITE, lambda mu, access, at, size, value, data: past.append(at),
                  begin=PLAYER + len(sndh), end=HEADER - 1)
    for i, (file, one, tune) in enumerate(zip(files, lone, tunes)):
        name = os.path.basename(file)
        ring = m.ring(core, core[tune:])
        m.timers = Timers.of_machine(m, 0)
        if i % 2:
            m.call(PLAYER + 4)
        _, advance = m.call(PLAYER, d0=i + 1, a4=ring or 0)
        assert m.read(PLAYER + at + word(core, 24), 1)[0] & 1, "%s: init fails" % name
        assert not past, "%s: init of subtune %d writes up to %d bytes past the end of the" \
            " file" % (name, i + 1, max(past) + 1 - PLAYER - len(sndh))
        m.timers.effects = core[tune + 8] & 15
        got = []
        for _ in range(count):
            if ring:
                m.call(advance, d0=1)
            m.log.clear()
            m.call(PLAYER + 8)
            while mixed and not m.read(PLAYER + at - 2, 1)[0]:
                m.call(PLAYER + 8)      # a callback without a row
            for effect in m.timers.due(MFP_CLOCK / word(core, tune + 6)):
                m.tick(VECTORS[effect])
            got.append(tuple(m.log))
        for frame, (mine, other) in enumerate(zip(got, alone(file, one, count))):
            assert mine == other, "%s, subtune %d, plays frame %d otherwise than alone: %s" \
                " where %s" % (name, i + 1, frame, mine[:8], other[:8])
    m.call(PLAYER + 4)
    assert not past, "a call or a tick writes past the end of the file"
    end = min(images)
    assert m.read(PLAYER + at + table, end - table) == core[table:end], \
        "init or a tick writes in the file's bound tunes"
    return "%d tunes, %d reader%s, %s" % (
        len(files), len(images), "s" if len(images) > 1 else "",
        "%d copied into a room of %d bytes" % (copied, table - room) if room
        else "no room")


def main():
    flags = [a for a in sys.argv[1:] if a.startswith("-") and not a.startswith("-frames")]
    count = next((int(a[len("-frames"):]) for a in sys.argv[1:] if a.startswith("-frames")), 24)
    kit = os.path.join(ROOT, "doc", "conformance", "tunes")
    files = []
    for one in sorted(os.listdir(kit)):
        if one.endswith(".ymxr") and not one.endswith(("-dtx7.ymxr", "wrong-version.ymxr")):
            with open(os.path.join(kit, one), "rb") as file:
                if struct.unpack(">H", file.read(8)[6:])[0] == 50:
                    files.append(os.path.join(kit, one))
    # the first tool of the run builds the classes if that is needed
    tool("ymxr-bind", "-host", data=open(files[0], "rb").read())
    work = tempfile.mkdtemp()
    with ThreadPoolExecutor(4) as pool:
        sets = [files]
        if "-abs" not in flags:         # absolute reads need no room
            sets.append(far(work))
        sets.append([os.path.join(kit, "voices.ymxr"), pitched(work)])
        said = [play(one, flags, count, pool) for one in sets]
    print("ymxr-sndh%s: %s: each subtune plays its first %d frames as alone on the full core"
          % ("".join(" " + one for one in flags), "; ".join(said), count))


if __name__ == "__main__":
    main()
