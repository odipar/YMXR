"""Trace ymxr_mat and ymxr_mnew of the buffered core on a tune, not part
of the rig: trace.py TUNE FRAMES [flags]."""
import sys, os, tempfile
W = '/Users/rapido/git/YMXR-473-work/p3b'
os.environ['TMPDIR'] = W + '/tmp'
tempfile.tempdir = W + '/tmp'
os.environ['DTX_REPO'] = os.path.expanduser('~/git/DTX')
os.environ['DTX_WRITE'] = os.path.expanduser('~/git/DTX/bin/dtx-write')
tune, frames = sys.argv[1], int(sys.argv[2])
sys.argv = ['x'] + sys.argv[3:]
sys.path.insert(0, W + '/tree/68k/test/emu')
import test_ymxr as t
from unicorn.m68k_const import *
t.DEFINES[:] = ([t.DEFER_ON] if t.DEFER else []) + ([t.MAP_ON] if t.MAP else [])
plain, buffered = t.buffered_builds()
work = tempfile.mkdtemp(prefix='trace')
pair = t.buffered_pair(tune, work, plain, buffered, t.BUFFERED_AHEAD)
tn, one, other = pair
sy = other.symbols
regs = [UC_M68K_REG_D0 + i for i in range(8)]
def at(label):
    return t.CODE + sy[label]
def show(name):
    def hook(mu, address, size, data):
        d = [mu.reg_read(r) for r in regs]
        a3 = mu.reg_read(UC_M68K_REG_A3)
        a2 = mu.reg_read(UC_M68K_REG_A2)
        print(name, ' '.join('%08X' % x for x in d), 'a2 %X a3 %X' % (a2, a3))
    return hook
for label in ('ymxr_mat', 'ymxr_mnew', 'ymxr_mtake'):
    other.mu.hook_add(t.UC_HOOK_CODE, show(label), begin=at(label), end=at(label))
def step(mu, address, size, data):
    d = [mu.reg_read(r) for r in regs]
    print('  pc %X' % (address - t.CODE - sy['ymxr_mnew']), 'd3 %08X d4 %08X d5 %08X d6 %08X d7 %08X' % tuple(d[3:8]))
if os.environ.get('STEP'):
    other.mu.hook_add(t.UC_HOOK_CODE, step, begin=at('ymxr_mnew'), end=at('ymxr_mnew') + 0x60)
for f in range(frames):
    print('frame', f)
    one.call('play', a0=t.BUFFERED_WS)
    other.call('play', a0=t.BUFFERED_WS)
