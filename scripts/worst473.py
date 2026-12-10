"""The frame of each tune named that costs most over the plain call, region
by region on both players: the effects, the register steps, the rest of
the player, the emitters, the code at play, the play call. worst473.py
TREE names..."""
import os, sys, tempfile, shutil, atexit
tempfile.tempdir = tempfile.mkdtemp(dir="/private/tmp/claude-504/s/030295990810/scratchpad")
atexit.register(shutil.rmtree, tempfile.tempdir, True)
tree = os.path.expanduser(sys.argv[1])
names = sys.argv[2:]
os.environ.setdefault("DTX_WRITE", os.path.expanduser("~/git/DTX/bin/dtx-write"))
sys.argv = ["x"]
sys.path.insert(0, os.path.join(tree, "68k", "test", "emu"))
import test_ymxr as t
sys.path.insert(0, os.path.expanduser("~/git/DTX/68k/test/emu"))
import test_dtx
t.with_movep(test_dtx)
plain, buffered = t.build([]), t.build([t.BUF_ON])
C = t.CODE
def regions(sy, code, extra):
    r = lambda a, b: (C + sy[a], C + sy[b])
    d = {"effects": r("ymxr_frame", "ymxr_regs"), "regs": r("ymxr_regs", "ymxr_played"),
         "player": (C, C + len(code))}
    if "ymxr_widereset" in sy:
        d["wide"] = r("ymxr_widereset", "ymxr_e_several_1")
    d.update(extra)
    return d
bs = buffered[1]
breg = regions(bs, buffered[0], {
    "eat": (C + bs["ymxr_eat"], C + bs["ymxr_bshapes"]), "emit": (C + bs["ymxr_etick"], C + bs["ymxr_bring"]),
    "helpers": (C + bs["ymxr_prow"], C + bs["ymxr_eat"]), "play": (C + bs["ymxr_bempty"], C + bs["ymxr_bclaim"]),
    "head": (C + bs["YMXR_advance"], C + bs["ymxr_frame"]), "tail": (C + bs["ymxr_played"], C + bs["ymxr_clrun"]),
    "code": (0x70100, 0x78000)})
preg = regions(plain[1], plain[0], {})
work = tempfile.mkdtemp()
for n in names:
    pair = t.buffered_pair(n, work, plain, buffered, 1)
    _, one, other = pair
    cp, cb = t.CyclesOn(test_dtx), t.CyclesOn(test_dtx)
    cp.attach(one, regions=preg); cb.attach(other, regions=breg)
    best = None
    for frame in range(t.BUFFERED_FRAMES):
        bp, bb = dict(cp.spent), dict(cb.spent)
        cb._settle(None); x = cb.cycles
        other.call("advance", a0=t.BUFFERED_WS)
        cp._settle(None); y = cp.cycles
        d0 = one.call("play", a0=t.BUFFERED_WS)
        cp._settle(None); p = cp.cycles - y
        other.call("play", a0=t.BUFFERED_WS)
        cb._settle(None); b = cb.cycles - x
        cp._settle(None)
        if d0 == 0xFFFFFFFF:
            break
        if best is None or b - p > best[0]:
            best = (b - p, frame, p, b, {k: cp.spent.get(k, 0) - bp.get(k, 0) for k in preg},
                    {k: cb.spent.get(k, 0) - bb.get(k, 0) for k in breg}, len(one.psg))
    o, f, p, b, rp, rb = best[:6]
    print("%s frame %d: plain %d, buffered %d, over %d, writes %d" % (os.path.basename(n), f, p, b, o, best[6]))
    print("   plain:    effects %5d  wide %5d  regs %4d  rest %4d  DTX %5d" % (
        rp["effects"], rp.get("wide", 0), rp["regs"], rp["player"] - rp["effects"] - rp["regs"] - rp.get("wide", 0),
        p - rp["player"]))
    inner = sum(rb[k] for k in rb if k not in ("player", "code"))
    print("   buffered: effects %5d  wide %5d  regs %4d  eat %4d  emit %4d  helpers %4d  code %4d  play %4d  head %4d  tail %4d  rest %4d  DTX %5d" % (
        rb["effects"], rb["wide"], rb["regs"], rb["eat"], rb["emit"], rb["helpers"], rb["code"], rb["play"],
        rb["head"], rb["tail"], rb["player"] - inner, b - rb["player"] - rb["code"]))
shutil.rmtree(work, ignore_errors=True)
