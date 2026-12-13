"""The cycles of the ticks on the two machines, not part of the rig:
tickcyc.py TREE ARGS runs the rig of TREE in this process with ARGS, a
-ticked run that leaves out -j, and counts each tick's cycles on each
machine with DTX's cycle counter (CallCycles): a line a tune, of the run
with the advance once a frame, with the ticks and their cycles on the
plain machine and on the buffered one. The copy check (copy_differs) is
left out, so a run goes on where the two handlers of copy from frame
differ; every other check of the run stays."""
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
sys.path.insert(0, os.path.join(t.DTX_REPO, "68k", "test", "emu"))
import test_dtx
t.with_movep(test_dtx)

spent, runs, tune = {}, {}, [None]
pair, interrupt = t.buffered_pair, t.Machine.interrupt


def paired(path, *rest):
    name = os.path.basename(path)
    runs[name] = runs.get(name, 0) + 1
    tune[0] = (name, runs[name])
    return pair(path, *rest)


def counted(self, vector):
    meter = t.CallCycles(test_dtx, self)
    meter.start()
    interrupt(self, vector)
    cycles = meter.stop()
    side = "buffered" if "ymxr_bcxon" in self.symbols else "plain"
    ticks, total = spent.get((tune[0], side), (0, 0))
    spent[(tune[0], side)] = (ticks + 1, total + cycles)


t.buffered_pair = paired
t.Machine.interrupt = counted
t.copy_differs = lambda *args: None
try:
    t.main()
finally:
    for name in sorted(runs):
        plain = spent.get(((name, 1), "plain"), (0, 0))
        buffered = spent.get(((name, 1), "buffered"), (0, 0))
        print("tickcyc %s: %d ticks, %d cycles on the plain machine, %d ticks, %d cycles on"
              " the buffered one, %+d" % (name, plain[0], plain[1], buffered[0], buffered[1],
                                          buffered[1] - plain[1]))
