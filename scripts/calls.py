"""Writes of each play call of a -ring trace, with the cycle past the mark.
usage: calls.py trace first_call last_call"""
import re, sys
WRITE = re.compile(r"ym write data reg=0x([0-9a-f]+) val=0x([0-9a-f]+) .* pc=([0-9a-f]+)")
MFPW = re.compile(r"mfp write \S+ ([0-9a-f]+)=0x([0-9a-f]+) video_cyc=(\d+) .* pc=([0-9a-f]+)")
VBLA = re.compile(r"^VBL=(\d+) clock=(\d+)")
CYCLE = re.compile(r"video_cyc=(\d+)")
NAMES = {0xfa07: 'IERA', 0xfa09: 'IERB', 0xfa11: 'ISRB', 0xfa13: 'IMRA', 0xfa15: 'IMRB', 0xfa19: 'TACR',
         0xfa1b: 'TBCR', 0xfa1d: 'TCDCR', 0xfa1f: 'TADR', 0xfa21: 'TBDR', 0xfa23: 'TCDR', 0xfa25: 'TDDR', 0xfa0f: 'ISRA'}
trace, lo, hi = sys.argv[1], int(sys.argv[2]), int(sys.argv[3])
writes, clock, frame = [], 0, 0
for line in open(trace, errors='replace'):
    v = VBLA.match(line)
    if v:
        frame += 1; clock = int(v.group(2)); continue
    w = WRITE.search(line)
    if w and int(w.group(3), 16) < 0xE00000:
        c = CYCLE.search(line)
        writes.append((frame, 'R%d' % int(w.group(1), 16), int(w.group(2), 16), int(w.group(3), 16), clock + (int(c.group(1)) if c else 0)))
        continue
    w = MFPW.search(line)
    if w and int(w.group(4), 16) < 0xE00000:
        a = int(w.group(1), 16) & 0xffff
        writes.append((frame, NAMES.get(a, hex(a)), int(w.group(2), 16), int(w.group(4), 16), clock + int(w.group(3))))
call, mark = 0, None
for f, reg, val, pc, cyc in writes:
    if reg == 'ISRB' and val == 0xDF:
        call += 1; mark = cyc
        if lo <= call <= hi: print('--- play call %d, frame %d, cycle %d' % (call, f, cyc))
        continue
    if lo <= call <= hi:
        print('  %+7d %-6s %3d  pc=%06x' % (cyc - mark, reg, val, pc))
