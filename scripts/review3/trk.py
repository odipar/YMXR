"""Each tune's tracked effects and WS_SKIP after init of the buffered core.
usage: trk.py [-map] tune..."""
import os, sys, struct
D = '/private/tmp/claude-504/s/030295990810/scratchpad/review3'
paths = [a for a in sys.argv[1:] if not a.startswith('-')]
mp = '-map' in sys.argv
sys.argv = ['test_ymxr.py'] + (['-map'] if mp else [])
sys.path.insert(0, D + '/tree/68k/test/emu')
import test_ymxr as t
t.DTX_WRITE = os.environ['DTX_WRITE']
t.DEFINES[:] = [t.MAP_ON] if mp else []
plain, buffered = t.buffered_builds()
sym = buffered[1]
for p in paths:
    r = t.buffered_pair(p, D + '/work', plain, buffered, 4)
    if isinstance(r, str):
        print('%-50s left out: %s' % (os.path.basename(p)[:50], r)); continue
    tune, one, m = r
    ws = t.BUFFERED_WS
    trk = ''.join('T' if m.byte(ws + sym['WS_FX'] + e * sym['FX_SIZE'] + t.equate('FX_TRK', sym)) else '-' for e in range(4))
    print('%-50s rate %3d effects %02X sync %d tracked %s skip %d' % (os.path.basename(p)[:50], tune.rate, tune.effects, bool(tune.syncs), trk, m.byte(ws + t.equate('WS_SKIP', sym))))
