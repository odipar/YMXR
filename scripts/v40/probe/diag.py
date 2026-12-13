"""The reads of a select the model flags as unresolved, not part of the
rig: diag.py TREE ARGS runs the rig of TREE in this process with ARGS,
which leave out -j, and prints each head's record of effect 0 (HEADS=1)
and, for each flagged read, the labels nearest below its address. With
DROP=1 the run goes on past the flagged reads, which it prints."""
import sys, os, tempfile, bisect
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

init, before, head = t.TickModel.__init__, t.TickModel.before, t.TickModel._head


def nearest(symbols, pc):
    labels = sorted((at, name) for name, at in symbols.items()
                    if isinstance(at, int) and 0 <= at <= pc + 0x10000)
    below = [x for x in labels if x[0] <= pc]
    return ", ".join("%s+%X" % (name, pc - at) for at, name in below[-3:])


def opened(self, m, symbols, tune):
    init(self, m, symbols, tune)
    self.symbols_ = symbols


def heading(self, mu, address, size, data):
    head(self, mu, address, size, data)
    r = self.heads[-1][0]
    if os.environ.get("HEADS") == "1":
        print("head %d, effect 0: %s" % (len(self.heads) - 1, " ".join(
            "%s=%X" % (k[3:], v) for k, v in r.items())))


def checked(self, f, timers):
    for frame, e, pc in self.unresolved:
        print("unresolved: frame %d, effect %d, $%X: %s" % (
            frame, e, pc, nearest(self.symbols_, pc)))
    if os.environ.get("DROP") == "1":
        self.unresolved = []
    return before(self, f, timers)


t.TickModel.__init__ = opened
t.TickModel._head = heading
t.TickModel.before = checked
t.main()
