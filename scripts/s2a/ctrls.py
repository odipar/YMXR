"""The control registers of the syncs at a start at play: ctrls.py tune..."""
import sys, os, tempfile
sys.path.insert(0, os.path.expanduser("~/git/YMXR-473/68k/test/emu"))
import test_ymxr as T
from unicorn import UC_HOOK_CODE
from unicorn.m68k_const import UC_M68K_REG_A7
plain, buffered = T.buffered_builds()
work = tempfile.mkdtemp(prefix="ctrls")
sy = buffered[1]
for path in sys.argv[1:]:
    tune, one, other = T.buffered_pair(path, work, plain, buffered, T.BUFFERED_AHEAD)
    seen = {}
    def hit(mu, address, size, data):
        sp = mu.reg_read(UC_M68K_REG_A7)
        ret = int.from_bytes(mu.mem_read(sp, 4), "big")
        v = mu.mem_read(ret, 12)
        key = ("%04X" % int.from_bytes(v[6:8], "big"), v[8], "%02X" % v[9], "%02X" % v[10])
        seen[key] = seen.get(key, 0) + 1
    at = T.CODE + sy["ymxr_pss"]
    other.mu.hook_add(UC_HOOK_CODE, hit, begin=at, end=at)
    for frame in range(T.BUFFERED_FRAMES):
        other.call("advance", a0=T.BUFFERED_WS)
        if one.call("play", a0=T.BUFFERED_WS) == 0xFFFFFFFF:
            break
        other.call("play", a0=T.BUFFERED_WS)
    print(os.path.basename(path), "effects", tune.effects, seen)
