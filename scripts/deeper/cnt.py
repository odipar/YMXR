"""Counts of following's halts and ends and the cycles of ymxr_mfq's paths:
cnt.py frames tune (ABS=1, MAP=1)."""
import sys
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/deeper/tools')
from common import *
t.PCREL = os.environ.get('ABS') != '1'
t.MOST_FRAMES = int(sys.argv[1])
if os.environ.get('LENGTH'):
    t.HOST_LENGTH = float(os.environ['LENGTH'])
sys.path.insert(0, os.path.join(t.DTX_REPO, '68k', 'test', 'emu'))
import test_dtx
t.with_movep(test_dtx)
defs = ['-dYMXR_PCREL=0'] if not t.PCREL else []
if os.environ.get('MAP') == '1':
    defs.append(t.MAP_ON)
plain, buffered = t.build(defs), t.build(defs + [t.BUF_ON])
sym = buffered[1]
# .halt is ymxr_mfq - 46 (clr.b FX_SELECT 4, clr.b FX_MARK 4 ...): from the listing
halt = sym['ymxr_mfq'] - (0x576 - 0x548)
regions = {'halt': (t.CODE + halt, t.CODE + halt + 4), 'off': (t.CODE + halt + 4, t.CODE + halt + 8),
           'mfq': (t.CODE + sym['ymxr_mfq'], t.CODE + sym['ymxr_mfq'] + 0x1a)}
now = sym['ymxr_mfq'] - (0x576 - 0x51E)
later = sym['ymxr_mfq'] - (0x576 - 0x508)
regions['now'] = (t.CODE + now, t.CODE + now + 6)
regions['later'] = (t.CODE + later, t.CODE + later + 6)
regions['mfqslow'] = (t.CODE + sym['ymxr_mfq'] + 0x1a, t.CODE + sym['ymxr_model'])
pair = t.buffered_pair(sys.argv[2], WORK, plain, buffered, 1)
_, one, other = pair
c = t.CyclesOn(test_dtx)
c.attach(other, regions=regions)
for f in range(t.MOST_FRAMES):
    other.call('advance', a0=t.BUFFERED_WS)
    if one.call('play', a0=t.BUFFERED_WS) == 0xFFFFFFFF:
        break
    other.call('play', a0=t.BUFFERED_WS)
print(os.path.basename(sys.argv[2])[:30], dict(c.spent))
