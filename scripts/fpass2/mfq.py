"""ymxr_mfq against floor(D / L) on chosen and random L and D: mfq.py tune (ABS=1, MAP=1)."""
import sys, random, struct
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/fpass2/tools')
from common import *
t.PCREL = os.environ.get('ABS') != '1'
t.MOST_FRAMES = 4
defs = ['-dYMXR_PCREL=0'] if not t.PCREL else []
if os.environ.get('MAP') == '1':
    defs.append(t.MAP_ON)
plain, buffered = t.build(defs), t.build(defs + [t.BUF_ON])
sym = buffered[1]
_, one, m = t.buffered_pair(sys.argv[1], WORK, plain, buffered, 1)
mu = m.mu
from unicorn.m68k_const import *
ws = t.BUFFERED_WS
def mfq(L, LF, D):
    lw = L if LF == 0 and L < 65536 else 0
    mu.mem_write(ws + sym['WS_L'], struct.pack('>I', L))
    mu.mem_write(ws + sym['WS_LF'], struct.pack('>H', LF))
    mu.mem_write(ws + sym['WS_LW'], struct.pack('>H', lw))
    for r, v in ((UC_M68K_REG_D0, lw), (UC_M68K_REG_D3, D), (UC_M68K_REG_A0, ws), (UC_M68K_REG_D2, 0x12345678)):
        mu.reg_write(r, v)
    sp = t.STACK + 0x8000
    mu.mem_write(sp - 4, struct.pack('>I', t.DONE))
    mu.reg_write(UC_M68K_REG_A7, sp - 4)
    mu.reg_write(UC_M68K_REG_SR, 0x2000)
    mu.emu_start(t.CODE + sym['ymxr_mfq'], t.DONE)
    assert mu.reg_read(UC_M68K_REG_D2) == 0x12345678
    return mu.reg_read(UC_M68K_REG_D3), lw
def want(L, LF, D, lw):
    Lf = L * 65536 + LF
    q = D * 65536 // Lf
    if not lw and (D + L + 1 >= 1 << 32 or q >= 65535 and D // (L + 1) >= 65535):
        return None
    return q
random.seed(473)
cases = [(49152, 0, 49152), (49152, 0, 49151 + 49152 * 65536), (49152, 0, 0xFFFFFFFF),
         (20000, 0, 0xFFFFFFFF), (49100, 15729, 49101), (49100, 15729, 49100 * 1000 + 240),
         (49100, 15729, 0x7FFFFFFF), (98304, 0, 98304 * 21844 + 98303), (65536, 0, 65536 * 7)]
for _ in range(1000):
    L = random.randrange(65536, 400000)
    LF = random.choice([0, random.randrange(1, 65536)])
    cases.append((L, LF, random.randrange(1 << 31, (1 << 32) - L - 1)))
cases += [(98304, 0, 3355392000), (98304, 0, (1 << 32) - 98306), (98304, 0, (1 << 32) - 98305),
          (65536, 0, (1 << 32) - 65538), (35108, 37449, 2147532800), (35108, 37449, 3355392000)]
for _ in range(4000):
    L = random.choice([random.randrange(1000, 65536), random.randrange(65536, 400000)])
    LF = random.choice([0, random.randrange(1, 65536)])
    D = random.choice([random.randrange(L + 1, L * 3), random.randrange(L + 1, 1 << 32)])
    cases.append((L, LF, D))
bad = far = 0
for L, LF, D in cases:
    if D < L:
        continue
    got, lw = mfq(L, LF, D)
    w = want(L, LF, D, lw)
    if w is None:
        far += 1
        ok = got == 0x7FFF0000 or got == D * 65536 // (L * 65536 + LF)
    else:
        ok = got == w
    if not ok:
        bad += 1
        if bad < 8:
            print('L %d+%d D %d: %d against %r' % (L, LF, D, got, w))
print('%d cases, %d wrong, %d past the limit' % (len(cases), bad, far))
