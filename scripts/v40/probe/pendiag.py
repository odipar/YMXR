"""The pending start of Timer A frame by frame, not part of the rig:
pendiag.py TREE FRAMES ARGS runs the rig of TREE in this process with
ARGS, which leave out -j, and after each play call of the first FRAMES
frames of each run prints the plain machine's vector of Timer A and its
FX_ARMED, Timer A's FX_PENDING on each machine, WS_XPEND
of the buffered machine where the tree defines it, and whether each
machine aims Timer A's handler of copy from frame (copy_state); under
-near, the events the frame's test finds to come."""
import sys, os, tempfile, collections
tree, most = sys.argv[1], int(sys.argv[2])
W = '/Users/rapido/git/YMXR-473-work'
TMP = W + '/s3/tmp'
os.makedirs(TMP, exist_ok=True)
os.environ['TMPDIR'] = TMP
os.environ['YMXR_JVM_FLAGS'] = '-Djava.io.tmpdir=' + TMP
os.environ['DTX_REPO'] = os.path.expanduser('~/git/DTX')
os.environ['DTX_WRITE'] = os.path.expanduser('~/git/DTX/bin/dtx-write')
tempfile.tempdir = TMP
sys.argv = ['test_ymxr.py'] + sys.argv[3:]
os.chdir(tree + '/68k/test/emu')
sys.path.insert(0, tree + '/68k/test/emu')
import test_ymxr as t

check, pair = t.copy_differs, t.buffered_pair
runs, tune = collections.Counter(), [None]


def paired(path, *rest):
    name = os.path.basename(path)
    runs[name] += 1
    tune[0] = (name, runs[name])
    return pair(path, *rest)


def shown(tune_, one, plain, other, buffered):
    caller = sys._getframe(1).f_locals
    frame = caller.get("frame")
    if frame is not None and frame < most:
        at = lambda name, s: t.equate(name, s)
        a = t.BUFFERED_WS + at("WS_FX", plain) + at("FX_PENDING", plain)
        b = t.BUFFERED_WS + at("WS_FX", buffered) + at("FX_PENDING", buffered)
        try:
            xp = "%02x" % other.byte(t.BUFFERED_WS + at("WS_XPEND", buffered))
        except Exception:
            xp = "-"
        p, q = t.copy_state(one, plain)[1][0], t.copy_state(other, buffered)[1][0]
        long_of = lambda m, addr: t.long_at(bytes(m.mu.mem_read(addr, 4)), 0)
        armed = t.BUFFERED_WS + at("WS_FX", plain) + at("FX_ARMED", plain)
        vec = "vector %06x, FX_ARMED %06x, " % (long_of(one, t.TIMER[0]["vector"]),
                                                long_of(one, armed))
        print("pendiag %s run %d frame %d: %sFX_PENDING %02x and %02x, WS_XPEND %s,"
              " aimed %s and %s%s" % (tune[0][0], tune[0][1], frame, vec, one.byte(a),
                                      other.byte(b), xp, p is not None, q is not None,
                                      ", the test %r" % (caller["acting"],)
                                      if caller.get("acting") else ""))
    return check(tune_, one, plain, other, buffered)


t.buffered_pair = paired
t.copy_differs = shown
t.main()
