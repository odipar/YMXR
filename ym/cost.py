#!/usr/bin/env python3
"""Calculates the cycles of the play call from the changes of the background
colour in a program with -perf.

Such a program of ymxr-prg makes the background red, calls play, and makes
it dark yellow. After two scanlines for each unit in the bar column of the
frame it sets the colour of the screen again, or at once if the tune file
does not have that column (BINARIES.md 4.12). On the core with the raster
monitor (68k/YMXR.S, YMXR_PERF), each handler of a tick combines a colour
with the background with an exclusive or, and does the same again at its
end.

This program reads a Hatari trace of these changes. The time from red to
yellow, without the ticks in it and without the ENTRY cycles of the SNDH
entry around play, is the work of the call: from the first instruction of
play in the core to its rts. The time from yellow to the colour of the
screen is the bar, with the ticks in it. doc/performance.md has the figures
and the method.

    ym/cost.py trace.txt
"""
import re
import sys

FRAME = 160256                  # a PAL frame of an ST, in cycles
LINE = 512                      # a scanline
WORK = 0x700                    # the work of the call
BAR = 0x330                     # the lines of the bar column
ENTRY = 487                     # the SNDH entry around play, per call
TICKS = (0x130, 0x747, 0x750, 0x777)    # combined with the background
WRITE = re.compile(r"write col addr=ff8240 col=(\w+) video_cyc_w=(\d+).*pc=([0-9a-f]+)")
ROM = 0xE00000


def read(path):
    """Returns every change of the palette by the program, in order, with its
    colour and its cycle. Changes by the operating system are left out."""
    out = []
    for line in open(path, errors="replace"):
        m = WRITE.search(line)
        if m and int(m.group(3), 16) < ROM:
            out.append((int(m.group(1), 16), int(m.group(2))))
    return out


def span(at, to):
    """The number of cycles between two times, which can be in two frames."""
    return to - at + (FRAME if to < at else 0)


def bands(writes, at, under):
    """Finds the ticks from writes[at] on, in which the background was the
    colour under. Returns the cycles of each tick, the cycles of the outer
    ticks together, and the write after the last one. A tick combines its
    colour with the current one, and sets that one again at its end. A
    write of the colour under the last one therefore ends one tick."""
    own, whole, nest = [], 0, []
    while at < len(writes):
        colour, now = writes[at]
        top = nest[-1][0] if nest else under
        if nest and colour == (nest[-2][0] if len(nest) > 1 else under):
            _, began, inner = nest.pop()
            took = span(began, now)
            own.append(took - inner)     # a tick without the ticks inside it
            if nest:
                nest[-1][2] += took
            else:
                whole += took            # a complete outer tick
        elif colour ^ top in TICKS:
            nest.append([colour, now, 0])
        else:
            break                        # the colour under the ticks ends
        at += 1
    return own, whole, at


def spans(writes):
    """Returns the work of the calls, the ticks and the bars, each as a list
    of cycles."""
    work, ticks, bars = [], [], []
    at = 0
    while at < len(writes):
        colour, opened = writes[at]
        at += 1
        if colour != WORK:
            continue
        own, inside, at = bands(writes, at, WORK)
        if at == len(writes) or writes[at][0] != BAR:
            continue                    # no yellow: skip this call
        ticks += own
        closed = writes[at][1]
        own, _, at = bands(writes, at + 1, BAR)
        ticks += own
        whole = span(opened, closed)
        if whole < FRAME // 2:          # longer: stopped in it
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
