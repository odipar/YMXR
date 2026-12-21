#!/usr/bin/env python3
"""The play call's cost, out of the palette writes of a program of -perf.

A program of ymxr-prg -perf paints the background red, calls play, paints
it dark yellow, and puts the screen's colour back after two scanlines for each
unit of the frame's bar column, at once where the tune file has none
(BINARIES.md 4.12). Each tick handler of the core with the raster monitor
in (68k/YMXR.S, YMXR_PERF) combines a colour with the background by an
exclusive or, and the same one again at its end. This reads a Hatari trace
of the writes to the background back: the red mark to the yellow mark,
less every tick band inside it and the ENTRY cycles of the SNDH entry
around the core's play, is the call's work, the core's play from its first
instruction to its rts; the yellow mark to the screen's colour is the bar,
the ticks inside it among its cycles. doc/performance.md has the figures
and the method.

    ym/cost.py trace.txt
"""
import re
import sys

FRAME = 160256                  # a PAL frame of an ST, in cycles
LINE = 512                      # a scanline
WORK = 0x700                    # the call's work
BAR = 0x330                     # the bar column's lines
ENTRY = 487                     # the SNDH entry around the core's play, a call
TICKS = (0x130, 0x747, 0x750, 0x777)    # combined with the background
WRITE = re.compile(r"write col addr=ff8240 col=(\w+) video_cyc_w=(\d+).*pc=([0-9a-f]+)")
ROM = 0xE00000


def read(path):
    """Every palette write the program made, in order: its colour and the
    cycle it landed on. A write from the operating system's code is
    not the monitor's and is left out."""
    out = []
    for line in open(path, errors="replace"):
        m = WRITE.search(line)
        if m and int(m.group(3), 16) < ROM:
            out.append((int(m.group(1), 16), int(m.group(2))))
    return out


def span(at, to):
    """The cycles between two marks, a frame's wrap included."""
    return to - at + (FRAME if to < at else 0)


def bands(writes, at, under):
    """The tick bands from writes[at] on, over the colour under: (the
    cycles each band's tick cost, the cycles the outermost bands took
    together, the write the bands end at). A tick combines its colour with
    the one it finds and puts that one back, so a write of the colour under
    the top of the nest closes one band."""
    own, whole, nest = [], 0, []
    while at < len(writes):
        colour, now = writes[at]
        top = nest[-1][0] if nest else under
        if nest and colour == (nest[-2][0] if len(nest) > 1 else under):
            _, began, inner = nest.pop()
            took = span(began, now)
            own.append(took - inner)     # a band alone, its nest out
            if nest:
                nest[-1][2] += took
            else:
                whole += took            # an outermost band, whole
        elif colour ^ top in TICKS:
            nest.append([colour, now, 0])
        else:
            break                        # the colour the bands are over ends
        at += 1
    return own, whole, at


def spans(writes):
    """(the calls' work, the ticks, the bars), each a list of cycles."""
    work, ticks, bars = [], [], []
    at = 0
    while at < len(writes):
        colour, opened = writes[at]
        at += 1
        if colour != WORK:
            continue
        own, inside, at = bands(writes, at, WORK)
        if at == len(writes) or writes[at][0] != BAR:
            continue                    # no yellow mark: no call to measure
        ticks += own
        closed = writes[at][1]
        own, _, at = bands(writes, at + 1, BAR)
        ticks += own
        whole = span(opened, closed)
        if whole < FRAME // 2:          # a span over a stop is no call
            work.append(whole - inside - ENTRY)
            if at < len(writes):
                bars.append(span(closed, writes[at][1]))
    return work, ticks, bars


def main():
    if len(sys.argv) != 2:
        print(__doc__.strip())
        return 2
    work, ticks, bars = spans(read(sys.argv[1]))
    if not work:
        print("the trace has no call")
        return 1
    work.sort()
    n = len(work)
    line = "calls %d, %d cycles on average, %d at the 99th in a hundred, %d at most (%.2f lines)" % (
        n, sum(work) / n, work[int(n * 0.99)], work[-1], work[-1] / LINE)
    if ticks:
        line += "; ticks %.2f a call, %d cycles each on average" % (
            len(ticks) / n, sum(ticks) / len(ticks))
    if bars:
        line += "; the bar %.2f lines on average, %.2f at most" % (
            sum(bars) / len(bars) / LINE, max(bars) / LINE)
    print(line)
    return 0


if __name__ == "__main__":
    sys.exit(main())
