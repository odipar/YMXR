"""The buffered core's init in cycles for a tune: without its schedule
(following), with it (the schedule), and with it at a host 10% long
(tracking, the fallback). usage: initcost.py tune... (MAP=1, ABS=1)."""
import sys
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/deeper/tools')
from common import *
t.MOST_FRAMES = 120
t.PCREL = os.environ.get('ABS') != '1'
sys.path.insert(0, os.path.join(t.DTX_REPO, '68k', 'test', 'emu'))
import test_dtx
t.with_movep(test_dtx)
defs = ['-dYMXR_PCREL=0'] if not t.PCREL else []
if os.environ.get('MAP') == '1':
    defs.append(t.MAP_ON)
plain, buffered = t.build(defs), t.build(defs + [t.BUF_ON])
for path in sys.argv[1:]:
    file, _ = t.convert(path, WORK)
    bound = t.bind(file, WORK)
    tune = t.Tune(bound, WORK)
    sbound = t.scheduled(path, WORK, plain, buffered, file, bound)
    L0 = t.MFP_CLOCK * 65536 // tune.rate
    said = []
    for what, loaded, length in (('following', bound, L0), ('the schedule', sbound, L0),
                                 ('tracking', sbound, L0 * 11 // 10)):
        if loaded is None:
            continue
        m = t.Machine(buffered[0], buffered[1], loaded)
        m.mu.mem_write(t.BUFFERED_HEAD, t.ring_header(5 * buffered[1]['FRAME_MAX'], length))
        c = t.CyclesOn(test_dtx)
        c.attach(m)
        c._settle(None)
        before = c.cycles
        assert m.call('init', a0=t.FILE, a1=t.BUFFERED_WS, a3=t.BUFFERED_HEAD) == 0
        c._settle(None)
        trk = ''.join('T' if m.byte(t.BUFFERED_WS + t.equate('WS_FX', buffered[1])
                                    + e * t.equate('FX_SIZE', buffered[1])
                                    + t.equate('FX_TRK', buffered[1])) == 1 else '-'
                      for e in range(4))
        said.append('%s %d (%s)' % (what, c.cycles - before, trk))
    print('%s: init %s' % (os.path.basename(path)[:40], ', '.join(said)))
