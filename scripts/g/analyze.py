"""G from one run's trace (run.sh): the play call's entry (P) in MFP cycles,
the residual against a least-squares line through the entries, G as the
largest spread of the residual within four consecutive frames, the largest
frame-to-frame step, the spread over the run; and for the frames with the
largest residuals what delayed the entry.
argv: rundir machine [skip] [-v]"""
import json, re, sys
from collections import Counter

CPU, MFP = 8021247.0, 2457600.0
K = MFP / CPU
dirn, machine = sys.argv[1], sys.argv[2]
skip = int(sys.argv[3]) if len(sys.argv) > 3 and sys.argv[3].isdigit() else 4
verbose = "-v" in sys.argv
run = json.load(open(dirn + "/run.json"))
sym = run["symbols"]
sndh = int(open("%s/at-%s.txt" % (dirn, machine)).read(), 16)
base = sndh + run["core"]
stub = sndh - run["stub"]
host = run["host"]
VEC = {0x134: "A", 0x120: "B", 0x114: "C", 0x110: "D"}
text = sorted((v, n) for n, v in sym.items() if not n.startswith(".") and v < 0x20000)


def where(pc):
    if stub <= pc < sndh:
        return "stub+%x" % (pc - stub)
    off = pc - base
    best = None
    for v, n in text:
        if v <= off:
            best = (n, off - v)
        else:
            break
    return "%s+%x" % best if best and off >= 0 else "%x" % pc


HIT = re.compile(r"^([HPR])\$([0-9a-f]+)\$([0-9a-f]+)\$([0-9a-f]+)")
IACK = re.compile(r"^mfp iack change old_vec=0x\w+ new_vec=0x(\w+) new_pc=0x(\w+) video_cyc=(\d+)")
EXC = re.compile(r"^cpu exception (\d+) currpc (\w+)")
VBLC = re.compile(r"^VBL=(\d+) clock=(\d+) e_clock_jitter=(\d+)")
VEV = re.compile(r"^VBL (\d+) video_cyc=(\d+) pending_cyc=(-?\d+)")
frames = []          # per P: dict
cur = dict(mfp=[], vbl=None, exc=None)
last_exc = None
hi = 0
started = False
for line in open("%s/trace-%s.txt" % (dirn, machine), errors="replace"):
    m = HIT.match(line)
    if m:
        k, vbl, fc, cc = m.group(1), int(m.group(2), 16), int(m.group(3), 16), int(m.group(4), 16)
        if k == "H":
            cur["H"] = (vbl, fc, cc)
            cur["preH"] = list(cur["mfp"])
            cur["mfp"] = []
        elif k == "P":
            cur["P"] = (vbl, fc, cc)
            cur["HtoP"] = list(cur["mfp"])
            cur["mfp"] = []
        else:
            cur["R"] = (vbl, fc, cc)
            cur["PtoR"] = list(cur["mfp"])
            frames.append(cur)
            cur = dict(mfp=[], vbl=None, exc=None)
        continue
    m = EXC.match(line)
    if m:
        last_exc = (int(m.group(1)), int(m.group(2), 16))
        if last_exc[0] == 28:
            cur["vblexc"] = last_exc
        continue
    m = IACK.match(line)
    if m:
        vec = int(m.group(1), 16)
        cur["mfp"].append((VEC.get(vec, hex(vec)), where(int(m.group(2), 16)), int(m.group(3)),
                           last_exc[1] if last_exc else None))
        continue
    m = VBLC.match(line)
    if m:
        cur["vbliack"] = (int(m.group(2)), int(m.group(3)))
        continue
    m = VEV.match(line)
    if m:
        cur["vev"] = (int(m.group(1)), int(m.group(2)))

frames = [f for f in frames if "P" in f and "H" in f][skip:]
n = len(frames)
t = [f["P"][2] * K for f in frames]                  # MFP cycles
# least squares t = a + b k
sk = sum(range(n)); st = sum(t); skk = sum(k * k for k in range(n)); skt = sum(k * v for k, v in enumerate(t))
b = (n * skt - sk * st) / (n * skk - sk * sk)
a = (st - b * sk) / n
r = [v - (a + b * k) for k, v in enumerate(t)]
g4, at4 = 0, 0
for k in range(n - 3):
    w = r[k:k + 4]
    if max(w) - min(w) > g4:
        g4, at4 = max(w) - min(w), k
steps = [abs(r[k + 1] - r[k]) for k in range(n - 1)]
g1 = max(steps)
spread = max(r) - min(r)
# the components: request to H and H to P, and P to R (the plain call's span)
hp = [(f["P"][2] - f["H"][2]) * K for f in frames]
pr = [(f["R"][2] - f["P"][2]) * K for f in frames]
res = dict(run=dirn.split("/")[-1], machine=machine, frames=n, slope=b, slope_cpu=b / K,
           g4=g4, g4_at=at4, g1=g1, spread=spread, rmin=min(r), rmax=max(r),
           hp=(min(hp), max(hp)), pr=(min(pr), max(pr), sum(pr) / n))
if host == "vbl":
    # the VBL's request at the frame's start: P's frame cycles is the entry's delay
    iack = [f.get("vbliack") for f in frames]
    starts = [f["H"][2] - f["H"][1] for f in frames]
    lat = [(i[0] - s) if i else None for i, s in zip(iack, starts)]
    res["iack_after_frame_start_cpu"] = (min(x for x in lat if x is not None), max(x for x in lat if x is not None))
    res["ejitter"] = dict(Counter(i[1] for i in iack if i))
# the cause of each frame among the largest residuals
order = sorted(range(n), key=lambda k: -r[k])
rmin_k = min(range(n), key=lambda k: r[k])
print(json.dumps(res))
show = order[:6] + [rmin_k]
for k in show:
    f = frames[k]
    line = "  frame %d: residual %+.0f MFP; H->P %.0f; P frame cycles %d" % (k + skip, r[k], hp[k], f["P"][1])
    if host == "vbl" and f.get("vbliack"):
        s = f["H"][2] - f["H"][1]
        line += "; VBL IACK at frame cycle %d (jitter %d), the CPU's pc %s" % (
            f["vbliack"][0] - s, f["vbliack"][1], where(f["vblexc"][1]) if f.get("vblexc") else "?")
    line += "; MFP before H %s; between H and P %s" % (
        [(v, h, c) for v, h, c, _ in f.get("preH", [])][-3:], [(v, h, c, where(p) if p else None) for v, h, c, p in f.get("HtoP", [])])
    print(line)
if verbose:
    for k in range(n):
        print(k + skip, "%.1f" % r[k], frames[k]["P"][1], "%.0f" % hp[k], "%.0f" % pr[k])
json.dump(dict(r=r, hp=hp, pr=pr, pfc=[f["P"][1] for f in frames]), open("%s/res-%s.json" % (dirn, machine), "w"))

# the parts: the host handler's entry (H) against a line through the H
# entries, and H to P; a clean frame has H within 12 MFP cycles of its least
# and H to P at its least
th = [f["H"][2] * K for f in frames]
sth = sum(th); skth = sum(k * v for k, v in enumerate(th))
bh = (n * skth - sk * sth) / (n * skk - sk * sk)
ah = (sth - bh * sk) / n
rh = [v - (ah + bh * k) for k, v in enumerate(th)]
lo = min(rh)
clean = [k for k in range(n) if rh[k] - lo < 12 and hp[k] - min(hp) < 1]
cr = [r[k] for k in clean]
gh = max(max(rh[k:k + 4]) - min(rh[k:k + 4]) for k in range(n - 3))
ghp = max(max(hp[k:k + 4]) - min(hp[k:k + 4]) for k in range(n - 3))
late = sum(1 for k in range(n) if rh[k] - lo >= 12)
hit = sum(1 for k in range(n) if hp[k] - min(hp) >= 1)
print(json.dumps(dict(parts=dict(g4_H=gh, g4_HtoP=ghp, frames_H_late=late, frames_HtoP_hit=hit,
                                 clean=len(clean), clean_spread=(max(cr) - min(cr)) if cr else None))))
