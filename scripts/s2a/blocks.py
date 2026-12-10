"""Frames whose register block has words, and how many words, for each
tune: blocks.py tune..."""
import sys, os, tempfile
sys.path.insert(0, os.path.expanduser("~/git/YMXR-473/68k/test/emu"))
import test_ymxr as T
from unicorn import UC_HOOK_CODE
from unicorn.m68k_const import UC_M68K_REG_D3
plain, buffered = T.buffered_builds()
work = tempfile.mkdtemp(prefix="blocks")
sy = buffered[1]
for path in sys.argv[1:]:
    pair = T.buffered_pair(path, work, plain, buffered, T.BUFFERED_AHEAD)
    tune, one, other = pair
    hist = {}
    def hit(mu, address, size, data):
        n = -((mu.reg_read(UC_M68K_REG_D3) & 0xFFFF) - 0x10000 if mu.reg_read(UC_M68K_REG_D3) & 0x8000 else -(mu.reg_read(UC_M68K_REG_D3) & 0xFFFF)) // 6
        hist[n] = hist.get(n, 0) + 1
    at = T.CODE + sy["ymxr_clpast"] + 4
    other.mu.hook_add(UC_HOOK_CODE, hit, begin=at, end=at)
    stone = {}
    def ymw(mu, address, size, data):
        op = int.from_bytes(mu.mem_read(address, 2), "big")
        if op in (0x36C0, 0x36C1):
            stone[address] = stone.get(address, 0) + 1
    other.mu.hook_add(UC_HOOK_CODE, ymw, begin=T.CODE + sy["ymxr_sregs"], end=T.CODE + sy["ymxr_ssync"])
    for frame in range(T.BUFFERED_FRAMES):
        other.call("advance", a0=T.BUFFERED_WS)
        if one.call("play", a0=T.BUFFERED_WS) == 0xFFFFFFFF:
            break
        other.call("play", a0=T.BUFFERED_WS)
    print(os.path.basename(path), sorted(hist.items()), "STONE writes", sum(stone.values()), len(stone))
