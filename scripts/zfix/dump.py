"""dump.py TREE EFFECTS FLAGS... TUNE: the rig's run of the tree at TREE
with the flags, and at each head of an advance past the model's pass
(ymxr_bmodeled) the record of each effect in EFFECTS (digits) printed,
field by field. The ring's frames are the heads' serials."""
import os
import sys
import tempfile

Z = "/Users/rapido/git/YMXR-473-work/zfix"
tree, effects, args = sys.argv[1], [int(c) for c in sys.argv[2]], sys.argv[3:]
emu = os.path.join(tree, "68k", "test", "emu")
os.environ["YMXR_JVM_FLAGS"] = "-Djava.io.tmpdir=" + Z + "/tmp"
os.environ["TMPDIR"] = Z + "/tmp"
os.environ["DTX_WRITE"] = os.path.expanduser("~/git/DTX/bin/dtx-write")
os.environ["DTX_REPO"] = os.path.expanduser("~/git/DTX")
sys.path.insert(0, emu)
os.chdir(emu)
sys.argv = ["test_ymxr.py"] + args
import test_ymxr as t

FIELDS = [("SEL", "FX_SELECT", 1), ("CNT", "FX_COUNT", 1), ("SHP", "FX_SHAPE", 1),
          ("FIRST", "FX_FIRST", 4), ("ROWS", "FX_ROWS", 4), ("CUT", "FX_CUT", 1),
          ("CRUN", "FX_CRUN", 1), ("MARK", "FX_MARK", 1), ("Q", "FX_Q", 1),
          ("T", "FX_T", 2), ("FSTOP", "FX_FSTOP", 4), ("FHALT", "FX_FHALT", 4),
          ("FROM", "FX_FROM", 4), ("FSTART", "FX_FSTART", 4), ("XD", "FX_XD", 2),
          ("XE", "FX_XE", 2), ("XDD", "FX_XDD", 3), ("XC", "FX_XC", 7), ("XN", "FX_XN", 1),
          ("XR", "FX_XR", 1), ("FPH", "FX_FPH", 4), ("PEND", "FX_PENDING", 1),
          ("PF", "FX_PF", 4), ("AMARK", "FX_AMARK", 1), ("BLOOK", "FX_BLOOK", 1),
          ("RUN", "FX_RUN", 1), ("AOK", "FX_AOK", 1), ("AS", "FX_AS", 4),
          ("AO", "FX_AO", 4), ("AR", "FX_AR", 4)]
WS = [("NEXT", "WS_NEXT", 4), ("LEFT", "WS_LEFT", 4)]
done = {}


def head(self, mu, address, size, data):
    head.orig(self, mu, address, size, data)
    s = self.m.symbols
    if "at" not in done:
        done["at"] = [(n, t.equate(f, s), k) for n, f, k in FIELDS
                      if f in s or f in ("FX_PENDING",)]
        done["ws"] = [(n, t.equate(f, s), k) for n, f, k in WS]
    f = len(self.heads) - 1
    wsl = " ".join("%s=%s" % (n, bytes(self.m.mu.mem_read(t.BUFFERED_WS + at, k)).hex())
                   for n, at, k in done["ws"])
    for e in effects:
        r = t.BUFFERED_WS + self.at["WS_FX"] + e * self.at["FX_SIZE"]
        line = " ".join("%s=%s" % (n, bytes(self.m.mu.mem_read(r + at, k)).hex())
                        for n, at, k in done["at"])
        print("head %d e%d %s | %s" % (f, e, line, wsl), flush=True)


head.orig = t.TickModel._head
t.TickModel._head = head
tempfile.tempdir = tempfile.mkdtemp(prefix="ymxr-dump-", dir=Z + "/tmp")
os.makedirs(Z + "/tmp", exist_ok=True)
try:
    t.main()
except SystemExit as ended:
    print("exit:", ended.code)
