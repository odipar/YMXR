"""The handlers of copy from frame on the two machines, not part of the
rig: copydiag.py TREE ARGS runs the rig of TREE in this process with
ARGS, which leave out -j, and at each frame where copy_state differs
prints Timer A's vector on each machine, the labels nearest below it,
and the two handlers; the run goes on past them."""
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

calls = [0]


def label(symbols, address):
    best = max(((at, name) for name, at in symbols.items()
                if isinstance(at, int) and t.CODE + at <= address), default=(0, "?"))
    return "%s+%X" % (best[1], address - t.CODE - best[0])


def differs(tune, one, plain, other, buffered):
    calls[0] += 1
    first, then = t.copy_state(one, plain), t.copy_state(other, buffered)
    if first != then:
        va = [t.long_at(bytes(m.mu.mem_read(t.TIMER[0]["vector"], 4)), 0) for m in (one, other)]
        print("call %d: plain %s, buffered %s; %r against %r" % (
            calls[0], label(plain, va[0]), label(buffered, va[1]), first[1], then[1]))
    return None


t.copy_differs = differs
t.main()
