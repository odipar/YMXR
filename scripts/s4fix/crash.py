"""crash.py RIG-ARGS: the rig's main with each machine's last 80 blocks
kept; where a call stops, the blocks by nearest symbol and the call count."""
import sys, os, tempfile, collections, bisect
W = '/private/tmp/claude-504/s/030295990810/scratchpad/s4fix'
TREE = os.environ.get('TREE', W + '/tree')
os.environ['TMPDIR'] = W + '/tmp'
tempfile.tempdir = W + '/tmp'
os.environ['DTX_REPO'] = os.path.expanduser('~/git/DTX')
os.environ['DTX_WRITE'] = os.path.expanduser('~/git/DTX/bin/dtx-write')
sys.path.insert(0, TREE + '/68k/test/emu')
os.chdir(TREE + '/68k/test/emu')
import test_ymxr as t
from unicorn import UC_HOOK_BLOCK
calls = collections.Counter()
orig_run = t.Machine._run
def near(m, addr):
    if not hasattr(m, '_sorted'):
        items = sorted((v, k) for k, v in m.symbols.items() if isinstance(v, int) and k in m.symbols.text)
        m._sorted = items
        m._keys = [v for v, k in items]
    off = addr - t.CODE
    i = bisect.bisect_right(m._keys, off) - 1
    if i < 0 or off > m._keys[-1] + 4096:
        return '%x' % addr
    return '%s+%d' % (m._sorted[i][1], off - m._sorted[i][0])
def run(self, at, name):
    if not hasattr(self, '_trail'):
        self._trail = collections.deque(maxlen=80)
        tr = self._trail
        def blk(mu, addr, size, data):
            tr.append(addr)
        self.mu.hook_add(UC_HOOK_BLOCK, blk)
    calls[(id(self), name)] += 1
    try:
        return orig_run(self, at, name)
    except AssertionError:
        print('stopped in', name, 'call', calls[(id(self), name)], 'advance calls', calls[(id(self), 'advance')])
        for a in self._trail:
            print('  ', near(self, a))
        raise
t.Machine._run = run
sys.argv = ['test_ymxr.py'] + sys.argv[1:]
t.main()
