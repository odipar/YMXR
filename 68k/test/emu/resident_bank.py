"""A host player with a resident bank (issue 543), under emulation.

Usage: resident_bank.py [-framesN] [-all] [flag ...] [tune.ymxr ...]

The default tunes are those of the conformance kit. ymxr-sndh -bank writes
a bank with the source tables that two or more of them share. With -all each
tune is in that call twice, so that the bank has every source table. The
player and the host tunes are made with this bank.

The check loads the bank below the player in memory, and then above it. It
loads one tune after another, at five addresses, and starts each tune twice:
first with a direct call to the player, and then through the example host of
68k/examples/game.S. With -buffered and -callbacks both starts are direct
calls, because init then reads more registers than the example sets.

The chip writes of the frames, with those of the ticks, must be the same as
in the SNDH file of the tune with the full core. The tools are those of bin/,
or of the directory in YMXR_TOOLS.
"""
import os
import struct
import subprocess
import sys
import tempfile
from concurrent.futures import ThreadPoolExecutor

from loaded_tunes import (GAME, HEAD, Machine, PLAYER, ROOT, VARIABLES, WORK, alone, long,
                          word)
from test_ymxr import assemble

TOOLS = os.environ.get("YMXR_TOOLS", os.path.join(ROOT, "bin"))
HEAD2, FAILED = 40, 0xFFFFFFFF
BANKS = (0x40000, 0x500000)         # below the player and every tune, and above


def tool(name, *args, data=b""):
    run = subprocess.run([os.path.join(TOOLS, name), "-silent", *args], input=data,
                         capture_output=True)
    assert run.returncode == 0, "%s %s: %s" % (name, args, run.stderr.decode())
    return run.stdout


def main():
    flags = [a for a in sys.argv[1:] if a.startswith("-") and not a.startswith("-frames")
             and a != "-all"]
    count = next((int(a[len("-frames"):]) for a in sys.argv[1:] if a.startswith("-frames")), 24)
    twice = 2 if "-all" in sys.argv else 1
    kit = os.path.join(ROOT, "doc", "conformance", "tunes")
    files = [a for a in sys.argv[1:] if not a.startswith("-")] or sorted(
        os.path.join(kit, one) for one in os.listdir(kit)
        if one.endswith(".ymxr") and one != "wrong-version.ymxr")
    fills = [a for a in flags if a == "-lazy" or a.startswith("-restore")]
    # this first tool also builds the classes if needed, so it runs alone
    bank = tool("ymxr-sndh", "-bank", *files * twice)
    path = os.path.join(tempfile.mkdtemp(), "game.ymi")
    open(path, "wb").write(bank)
    with ThreadPoolExecutor(4) as pool:
        tunes = list(pool.map(lambda file: tool(
            "ymxr-bind", "-host", "-use" + path, *fills, data=open(file, "rb").read()), files))
        sndhs = dict(zip(files, pool.map(lambda file: tool(
            "ymxr-sndh", "-carried", *flags, file), files)))
    direct = bool({"-buffered", "-callbacks"} & set(flags))
    game, _ = assemble("game.S", sources=os.path.join(ROOT, "68k", "examples"))
    shapes = {}
    for file, tune in zip(files, tunes):
        shapes.setdefault(bytes(tune[6:8]), []).append((file, tune))
    wants = {}
    played = banked = moved = 0
    for shape, of in shapes.items():
        named = [file for file, _ in of]
        player = tool("ymxr-sndh", "-host", "-use" + path, *flags, *named)
        plain = tool("ymxr-sndh", "-host", *flags, *named)
        core = player[word(player, 18):]
        size, room = long(player, 20), long(player, 28)
        assert (size, room) == (long(plain, 20), long(plain, 28)), \
            "the bank changes the workspace or the room"
        uses = [one for one in of if word(one[1], 4) == 2]
        assert uses or player == plain, "a player without a bank table is another file"
        for where in BANKS:
            m = Machine()
            m.mu.mem_write(PLAYER, player)
            m.mu.mem_write(WORK + size, b"\x5A" * 256)
            m.mu.mem_write(where, bank)
            m.mu.mem_write(GAME, game)
            m.mu.mem_write(VARIABLES, struct.pack(">IIHI", PLAYER, WORK, 0, where))
            places = (0x200000, 0x20002, (PLAYER + len(player) + 3) & ~3, 0x400000, 0x480006)
            for n, (file, tune) in enumerate(of):
                name, at = os.path.basename(file), places[n % len(places)]
                head = HEAD2 if word(tune, 4) == 2 else HEAD
                need = long(tune, 32) if head == HEAD2 else long(tune, 12)
                ring = m.ring(core, tune[head:])
                m.mu.mem_write(at, tune)
                if file not in wants:
                    wants[file] = alone(file, sndhs[file], count)
                for turn in ("first", "second"):
                    if direct or turn == "first":
                        said, advance = m.call(PLAYER, a4=ring or 0, a5=at, a6=WORK, d3=where)
                        got = m.frames(PLAYER + 8, count, advance if ring else 0, tune[head:])
                    else:
                        said, _ = m.call(GAME, a0=at, a1=VARIABLES)
                        got = m.frames(GAME + 4, count, 0, tune[head:], a1=VARIABLES)
                    assert said == 0, "%s: the %s init fails" % (name, turn)
                    for frame, (one, other) in enumerate(zip(got, wants[file])):
                        assert one == other, "%s at $%X, the bank at $%X, %s init: frame %d" \
                            " differs from its SNDH file: %s where %s" % (
                                name, at, where, turn, frame, one[:8], other[:8])
                if need <= room:
                    moved += 1
                    assert m.read(at, len(tune)) == tune, "%s: init writes the tune" % name
                assert m.read(where, len(bank)) == bank, "%s: a write in the bank" % name
                assert m.read(WORK + size, 256) == b"\x5A" * 256, \
                    "%s: a write past the workspace" % name
                played += 1
                banked += head == HEAD2
            if not uses:
                continue
            # init must fail for a bank with another id, and for an address
            # without a bank
            tune = uses[0][1]
            m.mu.mem_write(0x200000, tune)
            m.mu.mem_write(where + 8, bytes([bank[8] ^ 1]))
            for address in (where, 0x700000 + 0x10000):
                assert m.call(PLAYER, a5=0x200000, a6=WORK, d3=address)[0] == FAILED, \
                    "init plays a tune with another bank"
                m.log.clear()
                m.call(PLAYER + 8)
                assert not m.log, "play writes the chip where init failed"
                if direct:
                    continue
                m.mu.mem_write(VARIABLES + 10, struct.pack(">I", address))
                assert m.call(GAME, a0=0x200000, a1=VARIABLES)[0] == FAILED, \
                    "the example plays a tune with another bank"
                m.log.clear()
                m.call(GAME + 4, a1=VARIABLES)
                assert not m.log, "the example writes the chip where init failed"
        # a player made without a bank must not play a tune that uses one
        if uses:
            m = Machine()
            m.mu.mem_write(PLAYER, plain)
            m.mu.mem_write(0x200000, uses[0][1])
            assert m.call(PLAYER, a5=0x200000, a6=WORK, d3=BANKS[0])[0] == FAILED, \
                "a player without a bank plays a tune that uses one"
    print("ymxr-sndh -host%s, a bank of %d tables and %d bytes below and above the player:"
          " %d tunes loaded, %d with bank tables, %d in the room, two inits each: the first %d"
          " frames as in the SNDH file on the full core" % (
              "".join(" " + one for one in flags), word(bank, 6), len(bank), played, banked,
              moved, count))


if __name__ == "__main__":
    main()
