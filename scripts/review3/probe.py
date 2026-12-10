"""The words at the read site of effect 0's control column (c_16) and at
ymxr_ms0c after each init of a sequence of tunes on one buffered core."""
import os, sys, struct
D = '/private/tmp/claude-504/s/030295990810/scratchpad/review3'
paths = sys.argv[1:]
sys.argv = ['test_ymxr.py']
sys.path.insert(0, D + '/tree/68k/test/emu')
import test_ymxr as t
t.DTX_WRITE = os.environ['DTX_WRITE']
plain, buffered = t.buffered_builds()
sym = buffered[1]
bounds = {}
for p in paths:
    if p not in bounds:
        bounds[p] = t.bind(t.convert(p, D + '/work')[0], D + '/work')
blob, at = b'', {}
for p in bounds:
    blob += b'\0' * ((-len(blob)) % 256)
    at[p] = len(blob)
    blob += bounds[p]
m = t.Machine(buffered[0], sym, blob)
F = t.FILE
for p in list(bounds)[1:]:
    m.image(F + at[p], bounds[p])
w = lambda name: '%04X' % m.word(t.CODE + sym[name])
print('assembled: c_16 %s ms0c %s c_20 %s' % (w('c_16'), w('ymxr_ms0c'), w('c_20')))
for n, p in enumerate(paths):
    if n:
        m.call('stop', a0=t.BUFFERED_WS)
    m.mu.mem_write(t.BUFFERED_HEAD, struct.pack('>IIHHI', t.BUFFERED_RING, 5 * sym['FRAME_MAX'], 0, 0, 0))
    r = m.call('init', a0=F + at[p], a1=t.BUFFERED_WS, a3=t.BUFFERED_HEAD)
    print('init %d %-34s -> %d: c_16 %s ms0c %s c_20 %s' % (n + 1, os.path.basename(p)[:34], r, w('c_16'), w('ymxr_ms0c'), w('c_20')))
