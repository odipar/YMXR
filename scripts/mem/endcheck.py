"""The ring in the workspace past the end of a tune that plays once: on
the tree TREE, init without a header, play to the first -1, then four
more play calls, each -1 with no write of the chip or the MFP; and a
call of the advance, 0. endcheck.py TUNE [-map]"""
import os, sys, tempfile, shutil
emu = os.path.join(os.environ["TREE"], "68k", "test", "emu")
sys.path.insert(0, emu)
os.chdir(emu)
sys.argv = ["test_ymxr.py"] + sys.argv[2:] + ["-advance"]
import test_ymxr as t
tempfile.tempdir = tempfile.mkdtemp(prefix="ymxr-end-")
try:
    t.DEFINES[:] = [t.MAP_ON] if t.MAP else []
    code, symbols = t.build(t.DEFINES)
    t.FILE = t.placed(len(code))
    plain, buffered = t.buffered_builds()
    work = tempfile.mkdtemp()
    tune, one, other = t.buffered_pair(os.path.abspath(sys.argv[0] if False else os.environ["TUNE"]), work, plain, buffered, 0)
    n = 0
    while other.call("play", a0=t.BUFFERED_WS) != 0xFFFFFFFF:
        n += 1
    said = []
    for _ in range(4):
        other.psg.clear() if hasattr(other.psg, "clear") else None
        other.mfp.clear() if hasattr(other.mfp, "clear") else None
        said.append((other.call("play", a0=t.BUFFERED_WS), list(other.psg), list(other.mfp)))
    print("frames", n, "then", [(hex(d), len(p), len(m)) for d, p, m in said],
          "advance", other.call("advance", a0=t.BUFFERED_WS))
finally:
    shutil.rmtree(tempfile.tempdir, ignore_errors=True)
