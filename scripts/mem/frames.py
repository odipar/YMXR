"""The rig's -advance on the tree TREE with each tune's frames counted:
for each tune a line FRAMES with its name, the effects byte, the state
block's bytes, YMXR_FIXED and FRAME_MAX of the buffered core, the frames
the advance wrote on the ring of BUFFERED_AHEAD frames, the largest and
the average of them in bytes, from the slot's first byte to the end of
its code; with FRAMESEQ a folder, each tune's frames in order there, in
NAME.seq. frames.py ARGS, as test_ymxr.py reads them."""
import os, sys, tempfile, shutil

emu = os.path.join(os.environ["TREE"], "68k", "test", "emu")
sys.path.insert(0, emu)
os.chdir(emu)
sys.argv = ["test_ymxr.py"] + sys.argv[1:]
import test_ymxr as t

SIZES, PASS = [], [0]
first_init = t.Advances.__init__


def init(self, m, symbols):
    first_init(self, m, symbols)
    PASS[0] += 1
    if PASS[0] != 1:
        return

    def filled(mu, address, size, data):
        SIZES.append(mu.reg_read(t.UC_M68K_REG_A6) - mu.reg_read(t.UC_M68K_REG_A2))
    past = t.CODE + symbols["ymxr_clpast"] + 4
    m.mu.hook_add(t.UC_HOOK_CODE, filled, begin=past, end=past)


t.Advances.__init__ = init
first_tune = t.advance_tune


def advance_tune(name, path, work, plain, buffered, pair, most, models):
    del SIZES[:]
    PASS[0] = 0
    tune, other = pair[0], pair[2]
    s = other.symbols
    largest = first_tune(name, path, work, plain, buffered, pair, most, models)
    print("FRAMES %s effects %02X syncs %d state %d fixed %d frame_max %d frames %d"
          " largest %d average %.1f all %d slot %d" % (
              name.replace(" ", "_"), tune.effects, tune.syncs, tune.state,
              s["YMXR_FIXED"], s["FRAME_MAX"], len(SIZES), max(SIZES),
              sum(SIZES) / len(SIZES), largest, getattr(other, "slot", s["FRAME_MAX"])))
    if os.environ.get("FRAMESEQ"):
        with open(os.path.join(os.environ["FRAMESEQ"], name.replace(" ", "_") + ".seq"), "w") as f:
            f.write(" ".join(str(n) for n in SIZES) + "\n")
    return largest


t.advance_tune = advance_tune
tempfile.tempdir = tempfile.mkdtemp(prefix="ymxr-run-")
try:
    t.main()
finally:
    shutil.rmtree(tempfile.tempdir, ignore_errors=True)
