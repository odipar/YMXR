"""The figures of S of the 32 buffered cores of the rig (rig/68k): each
core assembled with rmac and a listing, the symbols SB_FRAME, SB_END,
SB_SYNC, SB_CLAIMS, FX_COPY, FX_NEAR, FRAME_MAX and the 16 words at
ymxr_sbe."""
import os, re, struct, subprocess, sys, tempfile, itertools
T = '/Users/rapido/git/YMXR-473-work/tools'
SRC = sys.argv[1] if len(sys.argv) > 1 else T + '/rig/68k'
SYMBOL = re.compile(r"\b([A-Za-z_]\w*) ([0-9A-F]{16})\s+[a-z]")
NAMES = ["SB_FRAME", "SB_END", "SB_SYNC", "SB_CLAIMS", "FX_COPY", "FX_NEAR", "FRAME_MAX"]
os.makedirs(T + '/tmp', exist_ok=True)
for cb, mp, df, pc, pf in itertools.product([0, 1], [0, 1], [0, 1], [1, 0], [0, 1]):
    d = ["-dYMXR_BUFFERED=1"]
    if pf: d.append("-dYMXR_PERF=1")
    if not pc: d.append("-dYMXR_PCREL=0")
    if df: d.append("-dYMXR_DEFER=1")
    if mp: d.append("-dYMXR_MAP=1")
    if cb: d.append("-dYMXR_CALLBACKS=1")
    work = tempfile.mkdtemp(dir=T + '/tmp')
    lst, out = work + '/core.lst', work + '/core.bin'
    r = subprocess.run(["rmac", "-m68000", "-fr", "-i" + SRC] + d + ["-l" + lst, "-o", out,
                        SRC + "/YMXR_sndh.S"], capture_output=True, text=True)
    if r.returncode:
        print("FAIL", d, r.stdout[-400:], r.stderr[-400:]); continue
    text = open(lst, encoding='latin-1').read()
    sym = {m.group(1): int(m.group(2), 16) for m in SYMBOL.finditer(text)}
    code = open(out, 'rb').read()
    sbe = [struct.unpack('>H', code[sym['ymxr_sbe'] + 2 * i: sym['ymxr_sbe'] + 2 * i + 2])[0] for i in range(16)]
    name = ('perf ' if pf else '') + ('pcrel' if pc else 'abs') + (' defer' if df else '') + (' map' if mp else '') + (' cb' if cb else '')
    print("%-26s %s sbe %s len %d" % (name, ' '.join('%s=%d' % (n, sym.get(n, -1)) for n in NAMES), sbe, len(code)))
    for p in (lst, out): os.remove(p)
    os.rmdir(work)
