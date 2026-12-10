import sys, os, struct
argv = sys.argv[1:]
mapflag = '-map' in argv
sys.argv = ['test_ymxr.py'] + (['-map'] if mapflag else [])
sys.path.insert(0, '/Users/rapido/git/YMXR-473/68k/test/emu')
import test_ymxr as t
t.PCREL = '-abs' not in argv
t.DEFINES[:] = ([t.MAP_ON] if mapflag else []) + (['-dYMXR_PCREL=0'] if not t.PCREL else [])
plain, buffered = t.buffered_builds()
names = t.buffered_names([argv[0]], None)
work = '/private/tmp/claude-504/s/030295990810/scratchpad/b2b1/tmp/w'
os.makedirs(work, exist_ok=True)
pair = t.buffered_pair(names[0], work, plain, buffered, t.BUFFERED_AHEAD)
tune, one, other = pair
mu = other.mu
S = buffered[1]
n = int(argv[1]) if len(argv) > 1 and argv[1].isdigit() else 1
from unicorn import UC_HOOK_MEM_WRITE, UC_HOOK_CODE
from unicorn.m68k_const import UC_M68K_REG_A2, UC_M68K_REG_PC
hits = []
def wr(mu_, access, address, size, value, data):
    hits.append((address, size, value, mu_.reg_read(UC_M68K_REG_PC), mu_.reg_read(UC_M68K_REG_A2)))
mu.hook_add(UC_HOOK_MEM_WRITE, wr, begin=t.BUFFERED_RING, end=t.BUFFERED_RING + 7)
a2s = []
def code(mu_, address, size, data):
    a = mu_.reg_read(UC_M68K_REG_A2)
    if not a2s or a2s[-1][1] != a:
        a2s.append((address - t.CODE, a))
mu.hook_add(UC_HOOK_CODE, code)
for k in range(n):
    other.call("advance", a0=t.BUFFERED_WS)
for h in hits[:8]:
    print("write", hex(h[0]), h[1], hex(h[2]), "pc", hex(h[3] - t.CODE), "a2", hex(h[4]))
for a in a2s[:40]:
    print("a2 at", hex(a[0]), hex(a[1]))
read = struct.unpack(">HH", mu.mem_read(t.BUFFERED_HEAD + 8, 4))
print("indices", read)
off = read[0]
for k in range(n):
    slot = t.BUFFERED_RING + off
    blk = bytes(mu.mem_read(slot, 8 + 28 + 2))
    block, mark, cnt = struct.unpack(">IHh", blk[:8])
    words = [struct.unpack(">BB", blk[8+2*i:10+2*i]) for i in range(14)]
    nxt = struct.unpack(">H", blk[36:38])[0]
    print("slot", hex(slot), "block", hex(block), "mark", mark, "count", cnt, -cnt//6, "words", words[:(-cnt//6)], "next", nxt)
    code = bytes(mu.mem_read(slot + S["BS_CODE"], 64))
    print("code", code.hex())
    off = nxt
