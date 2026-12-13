"""The calls whose handlers of copy from frame differ, not part of the
rig: aimdiff.py TREE ARGS runs the rig of TREE in this process with ARGS,
which leave out -j, with the copy check of TREE as it is (copy_differs)
reported at each call where it fails and the run going on past it: a line
a call with the tune, the frame and the two machines' handlers, then a
count a tune."""
import sys, os, tempfile, collections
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

check, pair = t.copy_differs, t.buffered_pair
calls, runs, tune = collections.Counter(), collections.Counter(), [None]


def paired(path, *rest):
    name = os.path.basename(path)
    runs[name] += 1
    tune[0] = (name, runs[name])
    return pair(path, *rest)


def differs(*args):
    wrote = check(*args)
    if wrote:
        calls[tune[0]] += 1
        frame = sys._getframe(1).f_locals.get("frame")
        if calls[tune[0]] <= 40:
            print("aimdiff %s run %d frame %s: %s" % (tune[0][0], tune[0][1], frame,
                                                      wrote[:400]))
    return None


t.buffered_pair = paired
t.copy_differs = differs
try:
    t.main()
finally:
    for (name, run), n in sorted(calls.items()):
        print("aimdiff %s run %d: %d calls differ" % (name, run, n))
    print("aimdiff: %d calls differ in all" % sum(calls.values()))
