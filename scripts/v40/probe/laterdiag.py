"""Which part of copy_later's window passes each aim, not part of the
rig: laterdiag.py TREE ARGS runs the rig of TREE in this process with
ARGS, which leave out -j, and counts the passes of copy_later by the
plain machine's state: the effect's start a tick performed, another
record with FX_PENDING set, or the effect's bit of ymxr_xnew alone."""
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

later, kinds = t.copy_later, collections.Counter()


def counted(one, plain, other, buffered, e, aimed):
    passed = later(one, plain, other, buffered, e, aimed)
    at = lambda name: t.equate(name, plain)
    record = [t.BUFFERED_WS + at("WS_FX") + f * at("FX_SIZE") for f in range(4)]
    pending = [one.byte(r + at("FX_PENDING")) for r in record]
    if pending[e]:
        kind = "the effect's start performed"
    elif any(pending):
        kind = "another record pending"
    else:
        kind = "the effect's bit of ymxr_xnew alone"
    kinds[(kind, passed)] += 1
    return passed


t.copy_later = counted
try:
    t.main()
finally:
    for (kind, passed), n in sorted(kinds.items()):
        print("laterdiag: %s, %s: %d" % (kind, "passed" if passed else "failed", n))
