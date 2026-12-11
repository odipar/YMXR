"""unit.py [N] [SEED]: ymxr_mpf then ymxr_mperf (where the switch is due)
of the base tree's buffered defer core against the copy's, on N random
records and frame lengths; the fields the rig and the pass read must be
equal, and d2, d4, d5, a0, a2, a3 kept."""
import sys, os, random, struct, tempfile
C = '/private/tmp/claude-504/s/030295990810/scratchpad/s4cost'
os.environ['TMPDIR'] = C + '/tmp'
tempfile.tempdir = C + '/tmp'
sys.argv_saved = sys.argv
sys.path.insert(0, C + '/tree/68k/test/emu')
import test_ymxr as t
from unicorn import Uc, UC_ARCH_M68K, UC_MODE_BIG_ENDIAN, UcError
from unicorn.m68k_const import *
N = int(sys.argv[1]) if len(sys.argv) > 1 else 2000
SEED = int(sys.argv[2]) if len(sys.argv) > 2 else 1
DEF = ["-dYMXR_BUFFERED=1", "-dYMXR_DEFER=1"] + sys.argv[3:]
cores = {}
for name, tree in (("base", C + "/base"), ("new", C + "/tree")):
    code, sym = t.assemble("YMXR.S", DEF, sources=tree + "/68k")
    cores[name] = (code, sym)
CODE, WS, SRC, STK, RET = 0x1000, 0x40000, 0x50000, 0x7F000, 0x800
REGS = {'d0': UC_M68K_REG_D0, 'd1': UC_M68K_REG_D1, 'd2': UC_M68K_REG_D2, 'd3': UC_M68K_REG_D3,
        'd4': UC_M68K_REG_D4, 'd5': UC_M68K_REG_D5, 'a0': UC_M68K_REG_A0, 'a2': UC_M68K_REG_A2,
        'a3': UC_M68K_REG_A3, 'a7': UC_M68K_REG_A7}

COV = {}
LABELS = {}
if os.environ.get("LST"):
    import re
    inside = False
    for line in open(os.environ["LST"], errors="replace"):
        m = re.match(r'\s*\d+\s+([0-9A-F]{8})\s+\S+\s+(\S+?):', line)
        if m:
            name = m.group(2)
            if name.startswith("ymxr_"):
                inside = name in ("ymxr_mpf", "ymxr_mperf")
                scope = name
            elif inside and name.startswith("."):
                LABELS[CODE + int(m.group(1), 16)] = scope + name

def machine(code, cover=False):
    mu = Uc(UC_ARCH_M68K, UC_MODE_BIG_ENDIAN)
    mu.ctl_set_cpu_model(UC_CPU_M68K_M68000)
    mu.mem_map(0, 0x100000)
    mu.mem_write(CODE, code)
    mu.mem_write(RET, b"\x4e\x71\x4e\x71")
    if cover:
        from unicorn import UC_HOOK_CODE
        def hit(mu, addr, size, data):
            if addr in LABELS and (LABELS[addr].startswith("ymxr_mpf.") or LABELS[addr].startswith("ymxr_mperf.")):
                COV[LABELS[addr]] = COV.get(LABELS[addr], 0) + 1
        mu.hook_add(UC_HOOK_CODE, hit)
    return mu

def call(mu, sym, name, regs):
    for k, v in regs.items():
        mu.reg_write(REGS[k], v & 0xFFFFFFFF)
    sp = STK
    sp -= 4
    mu.mem_write(sp, struct.pack(">I", RET))
    mu.reg_write(UC_M68K_REG_A7, sp)
    mu.emu_start(CODE + sym[name], RET, count=200000)
    return {k: mu.reg_read(r) for k, r in REGS.items()}

def L32(v): return struct.pack(">I", v & 0xFFFFFFFF)

def setup(mu, s, rec):
    mu.mem_write(WS, bytes(0x8000))
    mu.mem_write(SRC, bytes(0x10000))
    mu.mem_write(WS + s["WS_L"], L32(rec["Lc"]))
    mu.mem_write(WS + s["WS_LF"], struct.pack(">H", rec["Lf"]))
    mu.mem_write(WS + s["WS_LW"], struct.pack(">H", rec["Lw"]))
    mu.mem_write(WS + s["WS_EARLY"], bytes([rec["early"]]))
    fx = WS + s["WS_FX"]
    w = lambda off, data: mu.mem_write(fx + off, data)
    # sources: the running one at SRC+0x100, the armed one at SRC+0x8000
    for base, (R, RR, marks) in ((SRC + 0x100, rec["run"]), (SRC + 0x8000, rec["arm"])):
        mu.mem_write(base - 16 + s["DT_ROWS"], L32(R))
        mu.mem_write(base - 16 + s["DT_REPEAT"], L32(RR))
        rows = bytearray(R + 8)
        for m in marks:
            if m < len(rows): rows[m] = 0x80
        mu.mem_write(base, bytes(rows))
    for f in ("FX_FIRST", "FX_FIRST2", "FX_FIRST3"):
        w(s[f], L32(SRC + 0x100))
    w(s["FX_SHAPE"], bytes([rec["shape"] & 0xFF]))
    w(s["FX_ROWS"], L32(rec["rows"]))
    w(s["FX_SELECT"], bytes([rec["sel"]]))
    w(s["FX_COUNT"], bytes([rec["cnt"]]))
    w(s["FX_PENDING"], bytes([0x80]))
    w(s["FX_AOK"], bytes([rec["aok"]]))
    w(s["FX_ASEL"], bytes([rec["asel"]]))
    w(s["FX_AC"], bytes([rec["ac"]]))
    w(s["FX_AS"], L32(rec["AS"]))
    w(s["FX_AO"], L32(rec["AO"]))
    w(s["FX_AR"], L32(rec["AR"]))
    w(s["FX_ACTL"], bytes([rec["actl"]]))
    w(s["FX_APLACE"], L32(rec["aplace"]))
    A = s["ARMOFF"]
    w(s["FX_SHAPE"] + A, bytes([rec["ashape"] & 0xFF]))
    for f in ("FX_FIRST", "FX_FIRST2", "FX_FIRST3"):
        w(s[f] + A, L32(SRC + 0x8000))
    w(s["FX_ROWS"] + A, L32(rec["arows"]))
    w(s["FX_FROM"], L32(rec["from"]))
    w(s["FX_FSTOP"], L32(rec["fstop"]))
    w(s["FX_MARK"], bytes([0x55]))
    return fx

def read(mu, s, fx):
    r = lambda off, n: bytes(mu.mem_read(fx + off, n))
    out = {"PENDING": r(s["FX_PENDING"], 1)[0]}
    for f in ("FX_PF", "FX_PD", "FX_AS"):
        out[f] = struct.unpack(">I", r(s[f], 4))[0]
    for f in ("FX_AO", "FX_AR", "FX_FHALT", "FX_FROM", "FX_FIRST", "FX_ROWS"):
        out[f] = struct.unpack(">I", r(s[f], 4))[0]
    for f in ("FX_MARK", "FX_AOK", "FX_SHAPE"):
        out[f] = r(s[f], 1)[0]
    return out

LENGTHS = [(49152, 0), (40960, 0), (12288, 0), (35108, 37449), (49100, 15729), (98304, 0),
           (28000, 0), (61440, 0), (65535, 0), (65536, 0), (35000, 1)]
rnd = random.Random(SEED)
bad = 0
stats = {}
for i in range(N):
    Lc, Lf = rnd.choice(LENGTHS)
    Lw = Lc if (Lf == 0 and Lc < 65536) else 0
    shape = rnd.choice([0x80, 0, 1, 2, 3, 4, 5, 7, 9])
    R = rnd.choice([1, 2, 3, 8, 16, 40, 200, rnd.randint(1, 5000), 70000])
    loop = rnd.random() < 0.5
    RR = rnd.randint(0, max(0, R - 1)) if loop else R
    marks = [R - 1] + ([rnd.randint(0, R - 1)] if rnd.random() < 0.5 else [])
    aR = rnd.choice([1, 2, 5, 16, 100, rnd.randint(1, 3000)])
    aRR = aR if rnd.random() < 0.7 else rnd.randint(0, aR - 1)
    amarks = [aR - 1] + ([rnd.randint(0, aR - 1)] if rnd.random() < 0.5 else [])
    n = rnd.randint(1, 300000)
    r = rnd.choice([0, 1, 2, 5, 24, 100, 1000, 65535, 65536, rnd.randint(0, 70000)])
    AS = n - 1 - r
    T = 4 * 256
    rec = dict(Lc=Lc, Lf=Lf, Lw=Lw, early=rnd.choice([0, 0, 0, 0xFF]), shape=shape,
               rows=R if shape not in (0,) else rnd.randint(1, 9999),
               run=(R, RR, marks), arm=(aR, aRR, amarks),
               sel=rnd.choice([0, 1, 2, 3, 4, 5, 6, 7]), cnt=rnd.randint(0, 255),
               aok=rnd.choice([0, 0xFF, 0xFF, 0xFF]), asel=rnd.choice([0, 1, 2, 3, 4, 5, 6, 7, 7]),
               ac=rnd.randint(0, 255), AS=AS,
               AO=rnd.choice([0, -1, -rnd.randint(1, 60000), rnd.randint(0, 60000),
                              rnd.randint(-2**31, 2**31 - 1)]),
               AR=rnd.choice([0, 1, rnd.randint(0, R + 3), R - 1, R, R + 5]),
               actl=rnd.choice([0xE0, 0xA0, 0x80, 0xC8, 0x88]),
               aplace=rnd.choice([0, 1, rnd.randint(0, aR + 2)]),
               ashape=rnd.choice([0x80, 0, 1, 2, 3, 4, 6]),
               arows=aR if rnd.random() < 0.8 else rnd.randint(1, 5000),
               **{"from": rnd.choice([0, SRC + 0x8000]), "fstop": rnd.choice([0, 0xFFFFFFFF, rnd.randint(0, aR)])})
    if os.environ.get("VALID"):
        rec["aok"], rec["asel"] = 0xFF, rnd.randint(1, 7)
        rec["AS"] = n - 1 - rnd.choice([0, 0, 1, rnd.randint(0, 3000)])
        rec["AO"] = rnd.randint(-60000, 60000)
        rec["AR"] = rnd.randint(0, max(0, R - 1))
        rec["sel"] = rnd.randint(1, 7)
    res = {}
    for name in ("base", "new"):
        code, s = cores[name]
        mu = machine(code, cover=name == "new")
        fx = setup(mu, s, rec)
        regs = dict(d2=n, d4=0x11112222, d5=0x33334444, a0=WS, a2=fx, a3=0x55556666, d0=0, d1=0, d3=0)
        try:
            after = call(mu, s, "ymxr_mpf", regs)
            out = read(mu, s, fx)
            if out["PENDING"] == 0xFF and out["FX_PF"] <= n:
                after = call(mu, s, "ymxr_mperf", dict(after, d2=n, a2=fx))
                out = read(mu, s, fx)
                out["perf"] = 1
            elif name == "new" and out["PENDING"] == 0 and out["FX_PF"] == n:
                out["perf"] = 1
        except UcError as e:
            out = {"error": str(e)}
            after = regs
        kept = all(after[k] == (regs[k] & 0xFFFFFFFF) for k in ("d2", "d4", "d5", "a0", "a2", "a3"))
        res[name] = (out, kept)
    a, b = res["base"][0], res["new"][0]
    keys = ["PENDING"]
    if a.get("PENDING") == 0xFF:
        keys += ["FX_PF", "FX_PD", "FX_AS"]
    if a.get("perf"):
        keys = ["PENDING", "FX_PF", "FX_PD", "FX_AS", "FX_AO", "FX_AR", "FX_MARK", "FX_AOK",
                "FX_SHAPE", "FX_FIRST", "FX_ROWS", "perf"]
        if not a.get("FX_AOK"):
            keys.remove("FX_AO"); keys.remove("FX_AR")
        if a.get("FX_MARK") == 1:
            keys += ["FX_FHALT", "FX_FROM"]
    kind = ("perf" if a.get("perf") else "%02X" % a.get("PENDING", 0)) + ("/%d" % (Lw != 0))
    stats[kind] = stats.get(kind, 0) + 1
    diff = [k for k in keys if a.get(k) != b.get(k)]
    if diff or not res["new"][1] or "error" in a or "error" in b:
        bad += 1
        if bad <= 8:
            print("MISMATCH", i, diff, "kept", res["new"][1], {k: (a.get(k), b.get(k)) for k in diff + ["error", "FX_PF", "FX_PD", "FX_AS"]})
            print("   rec", {k: rec[k] for k in ("Lc", "Lf", "shape", "run", "AS", "AO", "AR", "asel", "ac", "early")}, "n", n)
print("cases", N, "mismatches", bad, sorted(stats.items()))
if LABELS:
    print("labels hit:", sorted(COV.items()))
    print("labels missed:", sorted(set(LABELS.values()) - set(COV)))
