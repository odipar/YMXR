# The descriptors the lookup writers of the named tune write: kinds.py tune
import sys, os, struct
path = sys.argv[1]
sys.argv = ['test_ymxr.py', '-map']
sys.path.insert(0, '/Users/rapido/git/YMXR-473/68k/test/emu')
import test_ymxr as t
t.MAP = True
t.PCREL = True
t.DEFINES[:] = [t.MAP_ON]
plain, buffered = t.buffered_builds()
S = buffered[1]
from unicorn import UC_HOOK_CODE
from unicorn.m68k_const import UC_M68K_REG_A7
_, one, other = t.buffered_pair(path, os.environ["TMPDIR"], plain, buffered, t.BUFFERED_AHEAD)
seen = {}
def hook(skip):
    def code(mu, address, size, data):
        ret = struct.unpack(">I", mu.mem_read(mu.reg_read(UC_M68K_REG_A7), 4))[0]
        off = struct.unpack(">H", mu.mem_read(ret + skip, 2))[0]
        seen[off] = seen.get(off, 0) + 1
    return code
other.mu.hook_add(UC_HOOK_CODE, hook(12), begin=t.CODE + S["ymxr_pl"], end=t.CODE + S["ymxr_pl"])
other.mu.hook_add(UC_HOOK_CODE, hook(0), begin=t.CODE + S["ymxr_pl0"], end=t.CODE + S["ymxr_pl0"])
for k in range(100):
    other.call("advance", a0=t.BUFFERED_WS)
    other.call("play", a0=t.BUFFERED_WS)
kinds = S["ymxr_kinds"] - S["ymxr_base"]
print("ymxr_kinds at", kinds, "descriptor size", S.get("KD_SIZE"))
for off, n in sorted(seen.items()):
    print("descriptor", off, "from ymxr_kinds", off - kinds, "times", n)
