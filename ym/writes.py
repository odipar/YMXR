#!/usr/bin/env python3
"""Compares the writes to the chip in two runs, register by register, from two
Hatari traces.

  hatari --fast-boot on --trace psg_write,video_vbl --trace-file a.txt A.PRG
  hatari --fast-boot on --trace psg_write,video_vbl --trace-file b.txt B.PRG
  python3 ym/writes.py a.txt b.txt

The cores of BINARIES.md have the same player, so a tune must result in the
same writes on each of them. This program shows if a switch changes the
tune. For every register it reports whether the values are the same and in
the same order, and if not, where the first difference is.

Counting starts in the first frame in which the player writes, because one
program can start a frame later than another: it first clears the screen.
FRAMES frames are compared from there. If one run has more values for a
register, but all values of the shorter one are the same, that is not a
difference. The longer run only played one more row.

If the length of a tick differs, the call continues at another time, and an
edge of a square can move to the other side of the end of a frame. This is
reported as one register with a difference at one write, and you would hear
one half that is slightly longer. If the player writes wrong values or uses
the wrong register, a register differs from an early write on and stays
different.
"""
import collections
import re
import sys

WRITE = re.compile(r"ym write data reg=0x([0-9a-f]+) val=0x([0-9a-f]+).*pc=([0-9a-f]+)")
ROM = 0xE00000
FRAMES = 900


def writes(path, frames=FRAMES):
    """Returns every write of the program, the first frame with a write, and
    the number of frames that were counted. The writes are returned by
    register and also as one list, in order."""
    by_frame = collections.defaultdict(list)
    frame = -1
    for line in open(path, errors="replace"):
        if line.startswith("VBL="):
            frame += 1
            continue
        m = WRITE.search(line)
        if not m or frame < 0 or int(m.group(3), 16) >= ROM:
            continue
        by_frame[frame].append((int(m.group(1), 16), int(m.group(2), 16)))
    if not by_frame:
        return -1, {}, []
    first = min(by_frame)
    flat = [w for f in range(first, first + frames) for w in by_frame.get(f, [])]
    per = collections.defaultdict(list)
    for reg, value in flat:
        per[reg].append(value)
    return first, per, flat


def parts(a, b):
    """The position of the first difference between two lists, or None if the
    shorter one is the start of the longer one, which happens at the end of
    the frames."""
    n = min(len(a), len(b))
    for i in range(n):
        if a[i] != b[i]:
            return i
    return None


def main(argv):
    if len(argv) != 3:
        print(__doc__.split("\n\n")[1].strip(), file=sys.stderr)
        return 2
    runs = [writes(path) for path in argv[1:]]
    for path, (first, _, flat) in zip(argv[1:], runs):
        if first < 0:
            print("no write of the program in " + path)
            return 1
        print("%s: %d writes over %d frames from frame %d"
              % (path, len(flat), FRAMES, first))
    (_, one, flat_one), (_, two, flat_two) = runs
    apart = 0
    edge = 0
    for reg in sorted(set(one) | set(two)):
        a, b = one.get(reg, []), two.get(reg, [])
        at = parts(a, b)
        if at is not None:
            apart += 1
            print("  R%-2d parts at write %d of %d and %d" % (reg, at, len(a), len(b)))
        elif len(a) != len(b):
            edge += 1
            print("  R%-2d receives the same %d values, and %d more in the longer run"
                  % (reg, min(len(a), len(b)), abs(len(a) - len(b))))
    if apart == 0:
        moved = sum(1 for x, y in zip(flat_one, flat_two) if x != y)
        print("  every register receives the same values in the same order"
              + (", %d at the window's edge" % edge if edge else "")
              + "; %d writes fall in another order between registers" % moved)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
