#!/usr/bin/env python3
"""Measures the halves of the square waves in a Hatari trace.

  hatari --fast-boot on --trace psg_write,video_vbl --trace-file a.txt A.PRG
  python3 ym/halves.py a.txt

For a square wave on a voice, a timer changes its volume register between a
level and 0, and you hear the length of each half. If you only compare the
values, their number, or the register at the end of each frame, a player
that writes the right values at the wrong times passes the test. This
program therefore looks at the times.

For every volume register in the trace it prints the number of writes, the
number of edges, the median length of a half, and how many halves are far
from it. That last figure is high for a player that breaks the phase of a
square. Once, the row that started a square wrote 0 to the voice between
two ticks, and DBA 5 had 2.4 per cent, against 0.2 for the reference player
(SPEC.md 1.9, experiments.md).

The halves do not have a meaning for a register with a digidrum, which has
the levels of a recording. A register that only rows write does not have a
timer. The program marks these, and reports the halves of the others.
"""
import re
import statistics
import sys

WRITE = re.compile(r"ym write data reg=0x([0-9a-f]+) val=0x([0-9a-f]+) "
                   r"video_cyc=(\d+) .* pc=([0-9a-f]+)")
ROM = 0xE00000
FRAME = 160256                  # a 50 Hz frame in 8 MHz cycles


def writes(path):
    """Returns every write of a program to R8, R9 and R10: the cycle, the
    register, the value, and the address of the instruction."""
    out = []
    frame = -1
    for line in open(path, errors="replace"):
        if line.startswith("VBL="):
            frame += 1
            continue
        m = WRITE.search(line)
        if not m or frame < 0:
            continue
        pc = int(m.group(4), 16)
        reg = int(m.group(1), 16)
        if pc >= ROM or reg < 8 or reg > 10:
            continue
        out.append((frame * FRAME + int(m.group(3)), reg,
                    int(m.group(2), 16) & 0x1F, pc))
    return out


def halves(all, reg):
    """Returns the times at which the voice changed between silent and loud,
    and the lengths between them."""
    edges = []
    on = None
    for at, r, value, _ in all:
        if r != reg:
            continue
        now = value != 0
        if now != on:
            edges.append(at)
            on = now
    spans = [b - a for a, b in zip(edges, edges[1:]) if b > a]
    return edges, spans


def main(argv):
    if len(argv) != 2:
        print(__doc__.split("\n\n")[1].strip(), file=sys.stderr)
        return 2
    all = writes(argv[1])
    if not all:
        print("no write to a volume register in " + argv[1])
        return 1
    frames = all[-1][0] // FRAME - all[0][0] // FRAME + 1
    print("%d frames" % frames)
    for reg in (8, 9, 10):
        of = [w for w in all if w[1] == reg]
        if not of:
            continue
        places = sorted({w[3] for w in of})
        edges, spans = halves(all, reg)
        # A timer writes a voice many times in a frame. A row writes it at
        # most once in a frame, and then the lengths are those of notes.
        driven = len(of) > 4 * frames
        head = "R%d: %d writes from %s, %d edges" % (
            reg, len(of), " ".join("%06x" % p for p in places), len(edges))
        if not driven or len(spans) < 8:
            print(head + ", a row's writes" if not driven else head)
            continue
        median = statistics.median(spans)
        short = sum(1 for d in spans if d < median * 0.6)
        long = sum(1 for d in spans if d > median * 1.6)
        print(head + ", the half %d cycles, %d under 60 per cent of it and "
              "%d over 160, %.1f per cent off"
              % (median, short, long, 100.0 * (short + long) / len(spans)))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
