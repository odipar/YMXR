"""Each start following reads, frame by frame: usage starts.py frames tune
(ABS=1, MAP=1, TREE). At each pass of ymxr_mfol, for each record with a
start (FX_MARK negative): the effect, the control byte, FX_FIRST against
FX_FROM, the select and count against the last followed start of the
effect, and after the pass FX_FSTOP and FX_FHALT - n. Then a count of the
starts that restart the source last followed with the same select and
count (where a cached q is right)."""
import sys, collections
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/fpass2/tools')
from common import *
t.PCREL = os.environ.get('ABS') != '1'
frames = int(sys.argv[1])
t.MOST_FRAMES = frames
sys.path.insert(0, os.path.join(t.DTX_REPO, '68k', 'test', 'emu'))
import test_dtx
t.with_movep(test_dtx)
defs = ['-dYMXR_PCREL=0'] if not t.PCREL else []
if os.environ.get('MAP') == '1':
    defs.append(t.MAP_ON)
plain, buffered = t.build(defs), t.build(defs + [t.BUF_ON])
sym = buffered[1]
_, one, other = t.buffered_pair(sys.argv[2], WORK, plain, buffered, 1)
ws = t.BUFFERED_WS
FX, SIZE = sym['WS_FX'], sym['FX_SIZE']
def rd(a, n):
    return int.from_bytes(bytes(other.mu.mem_read(a, n)), 'big')
last = {}
kinds = collections.Counter()
for f in range(frames):
    before = []
    for e in range(4):
        r = ws + FX + e * SIZE
        mark = rd(r + sym['FX_MARK'], 1)
        if mark >= 0x80:
            before.append((e, mark, rd(r + sym['FX_FIRST'], 4), rd(r + sym['FX_FROM'], 4),
                           rd(r + sym['FX_SELECT'], 1), rd(r + sym['FX_COUNT'], 1)))
    nxt = rd(ws + sym['WS_NEXT'], 4)
    left = rd(ws + sym['WS_LEFT'], 4)
    other.call('advance', a0=ws)
    if other.call('play', a0=ws) == 0xFFFFFFFF:
        break
    for e, mark, first, frm, sel, cnt in before:
        r = ws + FX + e * SIZE
        n = f
        fstop = rd(r + sym['FX_FSTOP'], 4)
        fhalt = rd(r + sym['FX_FHALT'], 4)
        followed = (~mark & 0x60) == 0 and sel & 7
        key = (first, sel & 7, cnt)
        k = 'unfollowed' if not followed else (
            'same source, select, count' if last.get(e) == key else
            'same source' if last.get(e) and last[e][0] == first else 'other source')
        if followed:
            last[e] = key
        kinds[k] += 1
        print('frame %d effect %d control %02X first %06X from %06X select %d count %d: %s; fstop %d halt n+%d' % (
            f, e, mark, first, frm, sel, cnt, k, fstop, (fhalt - f) & 0xFFFFFFFF if followed else -1))
print(dict(kinds))
