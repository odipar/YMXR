import sys, os, collections
argv = sys.argv[1:]
sys.argv = ['test_ymxr.py', '-map'] + argv[1:]
sys.path.insert(0, '/Users/rapido/git/YMXR-473/68k/test/emu')
import test_ymxr as t
from unicorn import UC_HOOK_CODE
t.PCREL = '-abs' not in sys.argv
t.DEFINES[:] = [t.MAP_ON] + (['-dYMXR_PCREL=0'] if not t.PCREL else [])
plain, buffered = t.buffered_builds()
names = t.buffered_names([argv[0]], None)
work = '/private/tmp/claude-504/s/030295990810/scratchpad/b2b1/tmp/w'
os.makedirs(work, exist_ok=True)
file, _ = t.convert(names[0], work)
bound = t.bind(file, work)
m = t.Machine(buffered[0], buffered[1], bound)
trail = collections.deque(maxlen=400)
def hook(mu, address, size, data):
    trail.append(address)
m.mu.hook_add(UC_HOOK_CODE, hook)
syms = sorted((v, k) for k, v in buffered[1].items() if isinstance(v, int) and 0 <= v < len(buffered[0]) and not k.startswith("."))
import bisect
def name(a):
    off = a - t.CODE
    i = bisect.bisect_right([v for v, _ in syms], off) - 1
    return "%s+%d" % (syms[i][1], off - syms[i][0]) if i >= 0 else hex(a)
pre = t.CODE + buffered[1]["ymxr_prefill"]
r = m.call("init", a0=t.FILE, a1=t.BUFFERED_WS, a3=0)
print("prefill PCs", [hex(a - pre) for a in trail if 0 <= a - pre < 0x400][-60:])
print("area", hex(m.area), "pages", m.pages)
print("init", hex(r), "FILE", hex(t.FILE), "code", len(buffered[0]), len(plain[0]))
for a in list(trail)[-400:]:
    print(name(a))
