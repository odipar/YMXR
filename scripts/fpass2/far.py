"""Following's halt frame for a source of R rows at the longest period,
T = 200 x 256 = 51,200 cycles, on effect 0 of a loaded subtune: the pass
run alone (the advance stopped at ymxr_bmodeled), n = 100, against
floor(R T / L) exactly. usage: far.py (TREE, ABS=1)."""
import sys, struct
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/fpass2/tools')
from common import *
t.MOST_FRAMES = 40
t.PCREL = os.environ.get('ABS') != '1'
defs = ['-dYMXR_PCREL=0'] if not t.PCREL else []
plain, buffered = t.build(defs), t.build(defs + [t.BUF_ON])
sym = buffered[1]
q = lambda f: t.equate(f, sym)
path = KIT + '/four-timers.ymxr'
FAKE = 0x7C000
for L, LF in ((49152, 0), (35108, 37449), (98304, 0)):
    for R in (1, 65535, 83886, 83887, 90000, 41943, 41944, 200000):
        tune, one, other = t.buffered_pair(path, WORK, plain, buffered, t.BUFFERED_AHEAD)
        m, ws = other, t.BUFFERED_WS
        fx = ws + q('WS_FX')
        for e in range(4):
            m.mu.mem_write(fx + e * q('FX_SIZE') + q('FX_MARK'), b'\0')
        m.mu.mem_write(fx + q('FX_MARK'), b'\xe0')
        m.mu.mem_write(fx + q('FX_SELECT'), b'\x07')
        m.mu.mem_write(fx + q('FX_COUNT'), b'\x00')
        m.mu.mem_write(fx + q('FX_SHAPE'), b'\x00')
        m.mu.mem_write(fx + q('FX_FIRST'), struct.pack('>I', FAKE))
        m.mu.mem_write(FAKE + q('DT_ROWS') - q('DT_PAYLOAD'), struct.pack('>I', R))
        m.mu.mem_write(ws + q('WS_EARLY'), b'\0')
        m.mu.mem_write(ws + q('WS_L'), struct.pack('>I', L))
        m.mu.mem_write(ws + q('WS_LF'), struct.pack('>H', LF))
        m.mu.mem_write(ws + q('WS_LW'), struct.pack('>H', L if L < 65536 and LF == 0 else 0))
        m.mu.mem_write(ws + q('WS_NEXT'), struct.pack('>I', 100))
        m.mu.mem_write(ws + q('WS_LEFT'), struct.pack('>i', -1))
        m.call('advance', a0=ws, at=t.CODE + sym['ymxr_bmodeled'])
        halt = m.long(fx + q('FX_FHALT'))
        select = m.byte(fx + q('FX_SELECT'))
        D = R * 51200
        exact = 100 + D * 65536 // (L * 65536 + LF)
        print('L %d+%d/65536 R %6d D %10d (%s 2^31, %s 2^32): halt %10d select %d; exact %10d %s' % (
            L, LF, R, D, '>=' if D >= 1 << 31 else '<', '>=' if D >= 1 << 32 else '<', halt,
            select, exact, 'same' if halt == exact else 'far' if halt == 100 + 0x7FFF0000 else 'WRONG'))
