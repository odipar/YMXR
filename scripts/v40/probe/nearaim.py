"""The frames of a switch's test against the effects the aim of copy
from frame tests, not part of the rig: nearaim.py TREE ARGS runs the rig
of TREE in this process with ARGS, which leave out -j. On the buffered
machine (t.Advances) it counts the calls of ymxr_bcxon, a call a frame prepared; a
call of ymxr_bnset with d1 4 + e marks a test of effect e's switch in
the frame whose aim comes next. At each call of ymxr_bcxon it reads
ymxr_xnew: 0 tests no effect, bit 7 is cleared, and otherwise the
highest of bits 3 to 0 is the effect tested. It prints, for each tune,
the frames with a test, the effects tested, the effects aimed (a bit of
ymxr_xon set by the call, read at ymxr_played) and the frames where the effect tested is one
whose switch the frame tests. With FREE=1 the rig's copy check is left
out, and with TRACE=N each call of ymxr_cread, ymxr_mperf, ymxr_bnset,
ymxr_bcxon and ymxr_played in the first N frames is printed."""
import sys, os, tempfile
tree = sys.argv[1]
W = '/Users/rapido/git/YMXR-473-work'
TMP = W + '/s3/tmp'
os.makedirs(TMP, exist_ok=True)
os.environ['TMPDIR'] = TMP
os.environ['YMXR_JVM_FLAGS'] = '-Djava.io.tmpdir=' + TMP
os.environ['DTX_REPO'] = os.path.expanduser('~/git/DTX')
os.environ['DTX_WRITE'] = os.path.expanduser('~/git/DTX/bin/dtx-write')
tempfile.tempdir = TMP
sys.argv = ['test_ymxr.py'] + sys.argv[2:]
os.chdir(tree + '/68k/test/emu')
sys.path.insert(0, tree + '/68k/test/emu')
import test_ymxr as t
from unicorn import UC_HOOK_CODE
from unicorn.m68k_const import UC_M68K_REG_D1

init = t.Advances.__init__


def opened(self, m, symbols):
    init(self, m, symbols)
    xnew, xon = t.CODE + symbols["ymxr_xnew"], t.CODE + symbols["ymxr_xon"]
    st = {"n": 0, "tests": {}, "tested": 0, "aimed": 0, "both": [], "last": None}

    def bnset(mu, address, size, data):
        d1 = mu.reg_read(UC_M68K_REG_D1) & 0xFF
        if d1 >= 4:
            st["tests"].setdefault(st["n"], set()).add(d1 - 4)

    def bcxon(mu, address, size, data):
        st["last"] = None
        x = m.byte(xnew)
        if x and not x & 0x80:
            e = max(i for i in range(4) if x >> i & 1)
            st["tested"] += 1
            st["last"] = (e, m.byte(xon))
            if e in st["tests"].get(st["n"], ()):
                st["both"].append((st["n"], e))
        st["n"] += 1

    def played(mu, address, size, data):
        if st["last"] is not None and m.byte(xon) & ~st["last"][1] & 0x0F:
            st["aimed"] += 1
        st["last"] = None

    m.mu.hook_add(UC_HOOK_CODE, bnset, begin=t.CODE + symbols["ymxr_bnset"],
                  end=t.CODE + symbols["ymxr_bnset"])
    m.mu.hook_add(UC_HOOK_CODE, bcxon, begin=t.CODE + symbols["ymxr_bcxon"],
                  end=t.CODE + symbols["ymxr_bcxon"])
    m.mu.hook_add(UC_HOOK_CODE, played, begin=t.CODE + symbols["ymxr_played"],
                  end=t.CODE + symbols["ymxr_played"])
    if os.environ.get("TRACE"):
        def trace(mu, address, size, data):
            if st["n"] < int(os.environ["TRACE"]):
                print("trace: frame %d, %s, ymxr_xnew %02X, ymxr_xon %02X" % (
                    st["n"], data, m.byte(xnew), m.byte(xon)))
        for label in ("ymxr_cread", "ymxr_mperf", "ymxr_bnset", "ymxr_bcxon", "ymxr_played"):
            m.mu.hook_add(UC_HOOK_CODE, trace, user_data=label, begin=t.CODE + symbols[label],
                          end=t.CODE + symbols[label])
    RUNS.append(st)


RUNS = []
t.Advances.__init__ = opened
if os.environ.get("FREE") == "1":
    t.copy_differs = lambda *args: None
try:
    t.main()
finally:
    for st in RUNS:
        print("nearaim: %d frames with a switch's test, %d tests of the aim, %d aims, "
              "%d tests of the aim in a frame testing the same effect's switch %s" % (
                  len(st["tests"]), st["tested"], st["aimed"], len(st["both"]),
                  st["both"][:5]))
