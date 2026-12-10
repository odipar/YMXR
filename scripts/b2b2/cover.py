# The writers and emitters of the buffered core with the lookup that each
# named tune reaches: advance and play, no tick, N frames.
# cover.py [-abs] [-framesN] tune...
import sys, os
argv = sys.argv[1:]
frames = next((int(a[7:]) for a in argv if a.startswith('-frames')), 400)
names = [a for a in argv if not a.startswith('-') and not a.startswith('+')]
extra = [a[1:] for a in argv if a.startswith('+')]
sys.argv = ['test_ymxr.py', '-map']
sys.path.insert(0, '/Users/rapido/git/YMXR-473/68k/test/emu')
import test_ymxr as t
t.MAP = True
t.PCREL = '-abs' not in argv
t.DEFINES[:] = [t.MAP_ON] + (['-dYMXR_PCREL=0'] if not t.PCREL else [])
plain, buffered = t.buffered_builds()
S = buffered[1]
from unicorn import UC_HOOK_CODE
WATCH = ["ymxr_pk", "ymxr_pk0", "ymxr_pl", "ymxr_pl0", "ymxr_ps", "ymxr_ps0", "ymxr_pmv",
         "ymxr_psq", "ymxr_pfill", "ymxr_pone", "ymxr_pt", "ymxr_pt0", "ymxr_pw", "ymxr_pw0",
         "ymxr_emove", "ymxr_elrow", "ymxr_lfill", "ymxr_rmove", "ymxr_runrow", "ymxr_move",
         "ymxr_fill"] + extra
work = os.environ["TMPDIR"]
for path in t.buffered_names(names, None):
    pair = t.buffered_pair(path, work, plain, buffered, t.BUFFERED_AHEAD)
    if isinstance(pair, str):
        print(os.path.basename(path), "left out:", pair)
        continue
    _, one, other = pair
    hits = {}
    at = {t.CODE + S[n]: n for n in WATCH if n in S}
    def code(mu, address, size, data):
        hits[at[address]] = hits.get(at[address], 0) + 1
    for a in at:
        other.mu.hook_add(UC_HOOK_CODE, code, begin=a, end=a)
    for k in range(frames):
        other.call("advance", a0=t.BUFFERED_WS)
        if other.call("play", a0=t.BUFFERED_WS) == 0xFFFFFFFF:
            break
    print("%-50s %s" % (os.path.basename(path)[:50], " ".join("%s:%d" % (n[5:], hits[n]) for n in WATCH if n in hits)))
