"""trace.py rig-arguments...: the rig, and where a call of the buffered
core stops with an error, its last 60 instructions by symbol."""
import sys, os, collections, bisect
D = '/private/tmp/claude-504/s/030295990810/scratchpad/s4b'
os.environ['TMPDIR'] = D + '/tmp'
os.environ['YMXR_JVM_FLAGS'] = '-Djava.io.tmpdir=' + D + '/tmp'
import tempfile
tempfile.tempdir = D + '/tmp'
TREE = os.path.expanduser('~/git/YMXR-473')
sys.path.insert(0, TREE + '/68k/test/emu')
os.environ['DTX_REPO'] = os.path.expanduser('~/git/DTX')
os.environ['DTX_WRITE'] = os.path.expanduser('~/git/DTX/bin/dtx-write')
sys.argv = ['test_ymxr.py'] + sys.argv[1:]
os.chdir(TREE + '/68k/test/emu')
import test_ymxr as t
from unicorn import *
from unicorn.m68k_const import *
orig = t.Machine._run
def _run(self, at, name):
    syms = self.symbols
    if 'ymxr_parm' not in syms and 'ymxr_ptail' not in syms:
        return orig(self, at, name)
    rev = getattr(self, '_rev', None)
    def nm(pc):
        off = pc - t.CODE
        i = bisect.bisect_right(self._keys, off) - 1
        return "%s+%d" % (self._rev[i][1], off - self._rev[i][0]) if i >= 0 and 0 <= off < len(self.code) else hex(pc)
    if rev is None:
        rev = sorted((v, k) for k, v in syms.items() if isinstance(v, int) and k.startswith(('ymxr_', 'YMXR_'))
                     and 0 <= v < len(self.code))
        self._rev = rev
        self._keys = [v for v, _ in rev]
        self._last = collections.deque(maxlen=60)
        last = self._last
        regs = [UC_M68K_REG_A0 + i for i in range(7)] + [UC_M68K_REG_D0 + i for i in range(8)]
        brk = set()
        for b in os.environ.get('BREAK', '').split():
            nmb, _, off = b.partition('+')
            brk.add(t.CODE + syms[nmb] + int(off or 0))
        def code(mu, addr, size, data):
            last.append((addr, [mu.reg_read(r) for r in regs]))
            if addr in brk:
                print("BREAK %-20s %s" % (nm(addr), " ".join("%x" % v for v in last[-1][1])))
                if os.environ.get('DUMP'):
                    for a, r in list(last)[-int(os.environ['DUMP']):]:
                        print("    %-28s %s" % (nm(a), " ".join("%x" % v for v in r)))
        self.mu.hook_add(UC_HOOK_CODE, code)
        if os.environ.get('WATCH'):
            w = int(os.environ['WATCH'], 0)
            seen = []
            def mem(mu, access, address, size, value, data):
                if len(seen) < 3:
                    seen.append(address)
                    print("WATCH %x access %d pc %s a7 %x" % (address, access, nm(mu.reg_read(UC_M68K_REG_PC)), mu.reg_read(UC_M68K_REG_A7)))
                    for a, r in list(last)[-int(os.environ.get('DUMP', '20')):]:
                        print("    %-28s %s" % (nm(a), " ".join("%x" % v for v in r)))
            self.mu.hook_add(UC_HOOK_MEM_READ | UC_HOOK_MEM_WRITE, mem, begin=w, end=w + 3)
    self._last.clear()
    try:
        return orig(self, at, name)
    except AssertionError:
        for a, r in self._last:
            print("  %-28s %s" % (nm(a), " ".join("%x" % v for v in r)))
        raise
t.Machine._run = _run
t.main()
