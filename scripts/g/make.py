"""Build a run: the SNDH file of a tune (ymxr-sndh -carried), the program
(BINARIES.md 4.4, built here so a 60 Hz tune can play from the VBL), the
core identified among the carried bins and assembled for its symbols.
argv: tune.ymxr host(vbl|tc) rows outdir [abs]
Writes outdir/YMXR.PRG, outdir/run.json."""
import json, os, struct, subprocess, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from syms import symbols

D = "/private/tmp/claude-504/s/030295990810/scratchpad/g"
T = D + "/tree"
BINS = T + "/target/classes/org/ymxr/68k"
tune, host, rows, out = sys.argv[1], sys.argv[2], int(sys.argv[3]), sys.argv[4]
absolute = "abs" in sys.argv[5:]
os.makedirs(out, exist_ok=True)
file = open(tune, "rb").read()
rate = struct.unpack(">H", file[6:8])[0]
flags = ["-silent", "-carried", "-tG"] + (["-abs"] if absolute else [])
r = subprocess.run([T + "/bin/ymxr-sndh"] + flags + (["-" + host] if rate == 50 else []),
                   input=file, capture_output=True)
if r.returncode:
    r = subprocess.run([T + "/bin/ymxr-sndh"] + flags, input=file, capture_output=True)
assert r.returncode == 0, r.stderr.decode()
sndh = r.stdout
open(out + "/TUNE.SND", "wb").write(sndh)
core = sndh.find(b"YMXS") - 12
# the carried core in the file
names = sorted(n for n in os.listdir(BINS) if n.startswith("YMXR_sndh") and n.endswith(".bin"))
found = None
for n in names:
    code = open(BINS + "/" + n, "rb").read()
    patched = 40 if "-map" in n else 36
    if sndh[core:core + 28] == code[:28] and sndh[core + patched:core + len(code)] == code[patched:] \
            and (core + len(code) >= len(sndh) or True):
        if found is None or len(code) > found[1]:
            found = (n, len(code))
assert found, "no carried core matches"
name = found[0]
defs = []
if "-perf" in name: defs.append("-dYMXR_PERF=1")
if "-lean" in name: defs += ["-dYMXR_NEST=0", "-dYMXR_AEOI=1"]
if "-abs" in name: defs.append("-dYMXR_PCREL=0")
if "-defer" in name: defs.append("-dYMXR_DEFER=1")
if "-map" in name: defs.append("-dYMXR_MAP=1")
if "-cb" in name: defs.append("-dYMXR_CALLBACKS=1")
lst = out + "/core.lst"
r = subprocess.run(["rmac", "-m68000", "-fr", "-l*" + lst, "-i" + T + "/68k"] + defs
                   + ["-o", out + "/core.bin", T + "/68k/YMXR_sndh.S"], capture_output=True)
assert r.returncode == 0, r.stdout + r.stderr
assert open(out + "/core.bin", "rb").read() == open(BINS + "/" + name, "rb").read()
sym = symbols(lst)
# the tag block's clock
end = sndh.find(b"HDNS")
clock = "VBL" if sndh.find(b"!V", 12, end) > 0 else "TC"
# the program, BINARIES.md 4.4: flags bit 1 for the VBL; the timer of 4.10
stub = bytearray(open(BINS + "/YMXR_prg.bin", "rb").read())
pre, cnt, ticks = 5, 192, 200
for t in range(rate, 401, rate):
    if 2457600 % t == 0:
        per = 2457600 // t
        hit = [(i + 1, per // d) for i, d in enumerate((4, 10, 16, 50, 64, 100, 200))
               if per % d == 0 and 1 <= per // d <= 256]
        if hit:
            pre, cnt, ticks = hit[0][0], hit[0][1] & 255, t
            break
if host == "vbl":
    fl = 2
else:
    assert clock == "TC", "the tune claims Timer C"
    fl = 0
struct.pack_into(">HHHLLHHH", stub, 10, 1, fl, rate, rows, core, pre, cnt, ticks)
prg = struct.pack(">HL", 0x601A, len(stub) + len(sndh)) + bytes(20) + bytes(2) + bytes(stub) + sndh + bytes(4)
assert len(prg) == 28 + len(stub) + len(sndh) + 4
open(out + "/YMXR.PRG", "wb").write(prg)
keep = {k: v for k, v in sym.items()}
json.dump(dict(tune=tune, host=host, rate=rate, rows=rows, core=core, corename=name, clock=clock,
               flags=fl, timer=[pre, cnt, ticks], stub=len(stub), symbols=keep),
          open(out + "/run.json", "w"))
print(os.path.basename(tune), host, "rate", rate, "core", name, "clock tag", clock,
      "timer", (pre, cnt, ticks), "sndh", len(sndh))
