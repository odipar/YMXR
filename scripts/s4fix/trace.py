"""trace.py RIG-ARGS: crash.py, and for each call of the buffered machine
the model's routines entered (WATCH, a regex over symbol names)."""
import sys, os, re, tempfile, collections, bisect
W = '/private/tmp/claude-504/s/030295990810/scratchpad/s4fix'
TREE = os.environ.get('TREE', W + '/tree')
os.environ['TMPDIR'] = W + '/tmp'
tempfile.tempdir = W + '/tmp'
os.environ['DTX_REPO'] = os.path.expanduser('~/git/DTX')
os.environ['DTX_WRITE'] = os.path.expanduser('~/git/DTX/bin/dtx-write')
sys.path.insert(0, TREE + '/68k/test/emu')
os.chdir(TREE + '/68k/test/emu')
import test_ymxr as t
from unicorn import UC_HOOK_BLOCK, UC_HOOK_CODE
WATCH = re.compile(os.environ.get('WATCH', r'ymxr_(m[a-z0-9]+|b(ref|one|fol|recut)|take|tick\d_(xunset|defer|rck|kept|arm[a-z]*))$'))
NCALLS = int(os.environ.get('NCALLS', '14'))
calls = collections.Counter()
orig_run = t.Machine._run
def run(self, at, name):
    if not hasattr(self, '_seen'):
        self._seen = []
        self._buf = 'ymxr_bfol' in self.symbols or 'YMXR_advance' in self.symbols
        if self._buf:
            for k, v in self.symbols.items():
                if k in self.symbols.text and WATCH.match(k):
                    def hit(mu, addr, size, data, k=k):
                        self._seen.append(k[5:])
                    self.mu.hook_add(UC_HOOK_CODE, hit, None, t.CODE + v, t.CODE + v)
    calls[(id(self), name)] += 1
    n = calls[(id(self), name)]
    del self._seen[:]
    try:
        return orig_run(self, at, name)
    finally:
        if self._buf and sum(c for (i, nm), c in calls.items() if i == id(self)) <= NCALLS * 3:
            ws = t.BUFFERED_WS
            mu = self.mu
            fx = self.symbols.get('WS_FX'); sz = self.symbols.get('FX_SIZE')
            info = ''
            if fx is not None and sz is not None:
                m = self.symbols
                def b(o): return mu.mem_read(ws + o, 1)[0]
                def l(o): return int.from_bytes(bytes(mu.mem_read(ws + o, 4)), 'big')
                recs = []
                for e in range(4):
                    r = fx + e * sz
                    s = 'M%02x' % b(r + m['FX_MARK'])
                    if 'FX_PENDING' in m: s += 'P%02x' % b(r + m['FX_PENDING'])
                    s += 'H%d' % l(r + m['FX_FHALT'])
                    recs.append(s)
                info = 'NEXT %d LEFT %08x ' % (l(m['WS_NEXT']), l(m['WS_LEFT'])) + ' '.join(recs)
            print('%-7s %3d %s | %s' % (name, n, ' '.join(self._seen), info))
t.Machine._run = run
sys.argv = ['test_ymxr.py'] + sys.argv[1:]
t.main()
